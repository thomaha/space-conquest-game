package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.AsteroidBelt;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketDemandProcessorTest {
    @Test void durableForecastUsesCompletedLocalWithdrawalsOnlyOnce() {
        var history = new HubStockHistory(List.of(
                new HubStockHistory.Day(1, Map.of("consumer_goods", new HubStockHistory.Flow(500, 900, false))),
                new HubStockHistory.Day(2, Map.of("consumer_goods", new HubStockHistory.Flow(300, 20, false))),
                new HubStockHistory.Day(3, Map.of("consumer_goods", new HubStockHistory.Flow(0, 0, false)))));
        var hub = new CommercialHub("hub", "body", 0, 10000, 0, 10, Map.of(), Map.of(), history);
        var demand = new java.util.HashMap<>(Map.of("consumer_goods", 280.0, "luxury_goods", 50.0));
        MarketDemandProcessor.includeDurableWithdrawals(demand, hub, 3);
        assertEquals(Map.of("consumer_goods", 400.0, "luxury_goods", 50.0), demand);
        demand.put("consumer_goods", 600.0);
        MarketDemandProcessor.includeDurableWithdrawals(demand, hub, 3);
        assertEquals(600.0, demand.get("consumer_goods"));
    }

    @Test
    void outputBenchmarkSetsTotalUseFloorWithoutAddingTheModeledUseAgain() {
        assertEquals(Map.of("steel", 100.0, "aluminum", 140.0),
                OpeningIndustryMarketDemand.withBenchmarkFloor(
                        Map.of("steel", 40.0, "aluminum", 140.0),
                        Map.of("steel", 100.0, "aluminum", 80.0)));
        assertEquals(Map.of("steel", 40.0),
                OpeningIndustryMarketDemand.withBenchmarkFloor(Map.of("steel", 40.0), Map.of()));
    }

    @Test
    void stoppedCorporateFactoryDoesNotCreateInputDemandFromItsUnusedCapacity() throws IOException {
        var initial = withProductionOutputDemand(state(1_000L), List.of("wood_chip_preparation"));
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var old = initial.empires().getFirst();
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), old.treasuryCredits(),
                old.corporateTaxRate(), old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(),
                known, old.activeShipDesignIds());
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "stopped-chipper", "earth", "wood_chip_preparation", owner.id(),
                IndustrialFacility.PRIVATE_CORPORATE, 1, 1_000, "industrial_worker", false, 0));
        var stopped = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(factory))
                .businessLedger(initial.businessLedger().withDecisions(Map.of(factory.id(),
                        new com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision(
                                0, false, "unfunded", 0, 1))))
                .build();

        var processor = new MarketDemandProcessor();
        var baseline = processor.refresh(initial, DataModelLoader.loadRaces()).getFirst();
        var refreshed = processor.refresh(stopped, DataModelLoader.loadRaces()).getFirst();
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.forFacility(stopped, factory);
        var maintenance = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                .dailyMaterialRequirements(stopped, factory);

        for (String input : recipe.inputsKg().keySet()) {
            double addedDemand = refreshed.activeOrders().get(input).demandKg()
                    - baseline.activeOrders().get(input).demandKg();
            assertEquals(Math.round(maintenance.getOrDefault(input, 0.0)), Math.round(addedDemand),
                    "A stopped corporate line should request only its maintenance input, not production stock: "
                            + input);
        }
    }

    @Test
    void openingSteelBenchmarkRemainsAHomeMarketDemandFloor() throws IOException {
        var initial = new com.spaceconquest.engine.GalaxyGenerator(43L)
                .generateGameState(2, 0, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = com.spaceconquest.engine.scenario.OpeningIndustryDefinition.load().getFirst();
        var openingSteel = initial.industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("steel_casting_rolling"))
                .findFirst().orElseThrow();
        var home = initial.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals(openingSteel.planetId())).findFirst().orElseThrow();
        long residents = home.populations().stream().mapToLong(Population::totalCount).sum();
        double targetKgPerDay = definition.residentAnnualOutputKgPerResident().get("steel")
                * residents / 365.0;
        var refreshed = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).stream()
                .filter(hub -> home.id().equals(hub.entityId())).findFirst().orElseThrow();

        assertTrue(refreshed.activeOrders().get("steel").demandKg() + 1.0 >= targetKgPerDay,
                "Opening steel demand should remain tied to the population benchmark: expected at least "
                        + targetKgPerDay + " kg/day, got " + refreshed.activeOrders().get("steel").demandKg());
    }

    @Test
    void residentServiceOperatingInputsCreateLocalMarketDemand() throws IOException {
        var initial = state(1_000L);
        var service = com.spaceconquest.engine.economy.ServiceSectorPolicy.load();
        double expectedInputKg = service.dailyRequiredServiceUnits(1_000L)
                * service.serviceUnitCostCredits() * service.consumerGoodsOperatingCostShare()
                / MarketProcessor.basePricePerKg(service.operatingInputMaterialId());

        var hub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();

        assertTrue(hub.activeOrders().get(service.operatingInputMaterialId()).demandKg() >= expectedInputKg);
    }

    @Test
    void settledServiceCategoryNeedsFeedLocalInputDemand() throws IOException {
        var initial = state(1_000L);
        long turn = initial.turn();
        var required = Map.of("basic", 1_000.0, "skilled", 500.0, "professional", 500.0);
        var delivered = Map.of("basic", 0.0, "skilled", 0.0, "professional", 0.0);
        var account = com.spaceconquest.engine.economy.ServiceDeliveryRecord.empty("earth")
                .settleAgainstCategories(0, 0, 0, 0, 0, 0, 2_000, 2_000, 0, turn, required, delivered);
        initial = initial.toBuilder().businessLedger(initial.businessLedger()
                .withServiceDeliveryRecord("earth", account)).build();
        double inputCredits = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load()
                .operatingInputCostCredits(required);
        double expectedKg = inputCredits / MarketProcessor.basePricePerKg("consumer_goods");

        var hub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();

        assertTrue(hub.activeOrders().get("consumer_goods").demandKg() >= expectedKg);
    }

    @Test
    void factoryMaintenanceForBootstrapToolsCreatesOrdersForLocallyProducedGrade() throws IOException {
        var initial = state(1_000L);
        var previous = initial.empires().getFirst();
        var owner = new Empire(previous.id(), previous.name(), previous.raceId(), previous.societyStructure(),
                previous.treasuryCredits(), previous.corporateTaxRate(), previous.controlledSystemIds(),
                previous.ministries(), previous.systemGovernorAssignments(), List.of("machine_tool_manufacturing"),
                previous.activeShipDesignIds());
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("metal-tools", "earth", "machine_tool_manufacturing", owner.id(),
                        IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
        var generation = com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition(factory.applicationId()).generation(1);
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                .learn(owner.id(), factory.applicationId(), 1);
        for (var requirement : generation.productRequirements().entrySet())
            knowledge = knowledge.learn(owner.id(), requirement.getKey(), requirement.getValue());
        initial = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(factory))
                .developmentKnowledge(knowledge).build();

        var hub = initial.commercialHubs().getFirst();
        var stockedOrders = new java.util.HashMap<>(hub.activeOrders());
        stockedOrders.put("metalworking_tools_l1", new MarketOrder("metalworking_tools_l1",
                1_000_000.0, 0, MarketProcessor.basePricePerKg("metalworking_tools_l1"), 0));
        initial = initial.withCommercialHubs(List.of(hub.withInventory(initial.turn(),
                hub.currentStoredWeightKg() + 1_000_000.0, stockedOrders)));

        var maintenance = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                .dailyMaterialRequirements(initial, factory).get("metalworking_tools_l0");
        var directUse = new MarketDemandProcessor().refreshOpeningUse(initial, DataModelLoader.loadRaces()).getFirst()
                .activeOrders().get("metalworking_tools_l1").demandKg();
        var market = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();

        assertTrue(maintenance > 0);
        assertEquals(directUse, market.activeOrders().getOrDefault("metalworking_tools_l1", new MarketOrder(
                        "metalworking_tools_l1", 0, 0, 0, 0)).demandKg(), 0.01,
                "A stocked produced grade must not receive duplicate refill demand for an unstocked lower grade");
        assertEquals(Math.round(maintenance), directUse, 0.01,
                "Maintenance demand is rounded to the nearest kg before market comparison");
        assertEquals(0.0, market.activeOrders().getOrDefault("metalworking_tools_l0",
                new MarketOrder("metalworking_tools_l0", 0, 0, 0, 0)).demandKg(), 0.01);
    }

    @Test
    void installedSolarPlantCreatesDemandForEachConstructionMaterial() throws IOException {
        var initial = state(1_000L);
        var previous = initial.empires().getFirst();
        var owner = new Empire(previous.id(), previous.name(), previous.raceId(), previous.societyStructure(),
                previous.treasuryCredits(), previous.corporateTaxRate(), previous.controlledSystemIds(), previous.ministries(),
                previous.systemGovernorAssignments(), List.of("electricity"), previous.activeShipDesignIds());
        var solar = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "solar", "earth", "solar_power", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 100, "technician", false, 0));
        var hub = initial.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("photovoltaic_panel_stock", new MarketOrder("photovoltaic_panel_stock", 500, 0, 1, 0));
        initial = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(solar))
                .commercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg() + 500, orders))).build();

        var refreshed = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();

        var expected = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                .dailyMaterialRequirements(initial, solar);
        expected.forEach((material, kg) -> assertTrue(refreshed.activeOrders().get(material).demandKg() >= kg,
                "Missing daily replacement demand for " + material));
    }

    @Test
    void facilityMaintenanceRequestsAndConsumesConstructionMaterials() throws IOException {
        var initial = state(1_000L);
        var previous = initial.empires().getFirst();
        var owner = new Empire(previous.id(), previous.name(), previous.raceId(), previous.societyStructure(),
                1e9, previous.corporateTaxRate(), previous.controlledSystemIds(), previous.ministries(),
                previous.systemGovernorAssignments(), List.of("electricity"), previous.activeShipDesignIds());
        var solar = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "solar", "earth", "solar_power", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 100, "technician", false, 0));
        var hub = initial.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("photovoltaic_panel_stock", new MarketOrder("photovoltaic_panel_stock", 500, 0, 1, 0));
        double stored = hub.currentStoredWeightKg() + 500;
        initial = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(solar))
                .commercialHubs(List.of(hub.withInventory(0, stored, orders)))
                .industryAccounts(List.of(com.spaceconquest.engine.industry.IndustryAccount.empty("solar")
                        .withOperatingCash(1e9))).build();

        var demandHub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();
        var requirements = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                .dailyMaterialRequirements(initial, solar);
        requirements.forEach((material, kg) -> assertTrue(demandHub.activeOrders().get(material).demandKg() >= kg));
        var result = new com.spaceconquest.engine.industry.IndustryMarketProcessor().process(
                initial.withCommercialHubs(List.of(demandHub)), Map.of("solar", 0), Map.of(), Map.of("solar", 0));

        assertTrue(result.industryAccounts().getFirst().maintenanceCostsCredits() > 0);
        requirements.forEach((material, kg) -> assertTrue(result.hubs().getFirst().activeOrders()
                .get(material).supplyKg() <= demandHub.activeOrders().get(material).supplyKg()));
        assertEquals(result.industryAccounts().getFirst().maintenanceCostsCredits(),
                1e9 - result.industryAccounts().getFirst().operatingCashCredits(), 1e-6);
    }

    @Test
    void orbitalStationMaintenanceCreatesLocalMarketDemand() throws IOException {
        var control = new StationModule("control", "Control module", StationModule.TYPE_CONTROL,
                1, 10_000, 0, 0, Map.of(), "technician", 1, true);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 4, List.of(control), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var initial = state(1_000L).toBuilder().orbitalStations(List.of(station))
                .commercialHubs(List.of(new CommercialHub("station-hub", station.id(), 0,
                        10_000, 0, 10, Map.of()))).build();

        var hub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).stream()
                .filter(value -> station.id().equals(value.entityId())).findFirst().orElseThrow();

        var requirements = com.spaceconquest.engine.macrostructure.OrbitalStationMaintenance
                .dailyMaterialRequirements(station);
        requirements.forEach((material, kg) -> assertTrue(hub.activeOrders().get(material).demandKg() >= kg));
    }

    @Test
    void orbitalResidentsDoNotCreatePlanetaryTransportFuelDemand() throws IOException {
        var residents = new Population("human", Map.of(25, 600L));
        var station = new OrbitalStation("station", "Orbital home", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 4, List.of(), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true, List.of(residents));
        var initial = state(0).toBuilder().orbitalStations(List.of(station))
                .commercialHubs(List.of(new CommercialHub("station-hub", station.id(), 0,
                        10_000, 0, 10, Map.of()))).build();

        var hub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).stream()
                .filter(value -> station.id().equals(value.entityId())).findFirst().orElseThrow();
        var emptyStationState = initial.toBuilder().orbitalStations(List.of(station.withPopulations(List.of()))).build();
        var emptyStationHub = new MarketDemandProcessor().refresh(emptyStationState, DataModelLoader.loadRaces())
                .stream().filter(value -> station.id().equals(value.entityId())).findFirst().orElseThrow();
        String fossil = com.spaceconquest.engine.economy.PlanetaryTransportPolicy.resourceId("fossilFuel");
        String biofuel = com.spaceconquest.engine.economy.PlanetaryTransportPolicy.resourceId("biofuel");

        assertEquals(emptyStationHub.activeOrders().get(fossil).demandKg(),
                hub.activeOrders().get(fossil).demandKg(), 1e-9);
        assertEquals(emptyStationHub.activeOrders().get(biofuel).demandKg(),
                hub.activeOrders().get(biofuel).demandKg(), 1e-9);
    }

    @Test
    void surfaceDefenseBatteryCreatesDemandForItsConstructionMaterials() throws IOException {
        var initial = state(1_000L);
        String weaponApplicationId = com.spaceconquest.engine.ship.CombatModuleCatalog.IDS.stream()
                .map(com.spaceconquest.engine.ship.CombatModuleCatalog::application)
                .filter(application -> application.combatModule() != null)
                .map(com.spaceconquest.engine.TechnicalApplication::id).findFirst().orElseThrow();
        var battery = new com.spaceconquest.engine.combat.PlanetaryDefenseBattery(
                "surface-battery", "earth", weaponApplicationId, 1, true);
        var forces = new com.spaceconquest.engine.combat.AuxiliaryForces(List.of(), List.of(
                new com.spaceconquest.engine.combat.AuxiliaryForces.OwnedBattery("terran", battery)));
        initial = initial.toBuilder().auxiliaryForces(forces).build();

        var hub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();
        var requirements = com.spaceconquest.engine.combat.BatteryMaintenance.dailyMaterialRequirements(battery);

        assertFalse(requirements.isEmpty());
        requirements.forEach((material, kg) -> assertTrue(hub.activeOrders().get(material).demandKg() >= kg,
                "Missing daily replacement demand for surface battery material " + material));
    }

    @Test
    void surfaceDefenseBatteryPurchasesDailyMaterialReplacement() throws IOException {
        var initial = state(1_000L);
        var previous = initial.empires().getFirst();
        var owner = new Empire(previous.id(), previous.name(), previous.raceId(), previous.societyStructure(),
                1e9, previous.corporateTaxRate(), previous.controlledSystemIds(), previous.ministries(),
                previous.systemGovernorAssignments(), previous.unlockedTechIds(), previous.activeShipDesignIds());
        String weaponApplicationId = com.spaceconquest.engine.ship.CombatModuleCatalog.IDS.stream()
                .map(com.spaceconquest.engine.ship.CombatModuleCatalog::application)
                .filter(application -> application.combatModule() != null)
                .map(com.spaceconquest.engine.TechnicalApplication::id).findFirst().orElseThrow();
        var battery = new com.spaceconquest.engine.combat.PlanetaryDefenseBattery(
                "surface-battery", "earth", weaponApplicationId, 1, true);
        var requirements = com.spaceconquest.engine.combat.BatteryMaintenance.dailyMaterialRequirements(battery);
        var hub = initial.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        requirements.forEach((material, kg) -> orders.put(material,
                new MarketOrder(material, kg * 2, kg, 1, 0)));
        double addedStock = requirements.values().stream().mapToDouble(kg -> kg * 2).sum();
        hub = hub.withStorageCapacity(hub.currentStoredWeightKg() + addedStock + 1)
                .withInventory(initial.turn(), hub.currentStoredWeightKg() + addedStock, orders);
        var forces = new com.spaceconquest.engine.combat.AuxiliaryForces(List.of(), List.of(
                new com.spaceconquest.engine.combat.AuxiliaryForces.OwnedBattery("terran", battery)));
        initial = initial.toBuilder().empires(List.of(owner)).auxiliaryForces(forces)
                .commercialHubs(List.of(hub)).build();

        var result = com.spaceconquest.engine.combat.BatteryMaintenance.advance(initial,
                new java.util.HashMap<>(), Map.of());
        var remainingOrders = result.commercialHubs().getFirst().activeOrders();

        assertTrue(result.empires().getFirst().treasuryCredits() < owner.treasuryCredits());
        requirements.keySet().forEach(material -> assertTrue(remainingOrders.get(material).supplyKg()
                < orders.get(material).supplyKg(), "Battery did not purchase its replacement " + material));
    }

    @Test
    void orbitalStationMaintenanceCreatesDemandAndConsumesItsLocalReplacementStock() throws IOException {
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE, 1,
                0, 0, 0, Map.of(), "", 0, true, 0, 0, 10_000, 0);
        var commerce = new StationModule("commerce", "Commercial hub", StationModule.TYPE_COMMERCE, 1,
                0, 0, 0, Map.of(), "", 0, true, 0, 0, 0, 0);
        var station = new OrbitalStation("station", "Mining station", "sol", "belt", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(storage, commerce), Map.of(),
                0, 0, 100, 100, 100, 100, "steel", 0, true).withConstructionMaterialSources(Map.of("steel", 1_000.0))
                .withCargo(Map.of("steel", 100.0));
        var market = new CommercialHub("station-hub", station.id(), 0, 10_000, 0, 10,
                Map.of("steel", new MarketOrder("steel", 0, 0, 1, 0)));
        var initial = state(1_000L).toBuilder().orbitalStations(List.of(station))
                .commercialHubs(List.of(state(1_000L).commercialHubs().getFirst(), market)).build();

        var refreshed = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).stream()
                .filter(hub -> market.id().equals(hub.id())).findFirst().orElseThrow();
        var requirements = com.spaceconquest.engine.macrostructure.OrbitalStationMaintenance
                .dailyMaterialRequirements(station);
        var remaining = com.spaceconquest.engine.macrostructure.OrbitalStationMaintenance
                .consumeAvailableMaterials(station).storedCargoKg();

        assertTrue(refreshed.activeOrders().get("steel").demandKg() >= requirements.get("steel"));
        assertEquals(100.0, refreshed.activeOrders().get("steel").supplyKg(), 1e-9);
        assertEquals(100.0 - requirements.get("steel"), remaining.get("steel"), 1e-9);
    }

    @Test
    void orbitalConstructionWithoutStationMarketRequestsMaterialsAtItsPlanetaryMarket() throws IOException {
        var initial = state(1_000L);
        var station = new OrbitalStation("station", "Research orbital", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 36, List.of(), Map.of(), 0, 0,
                100, 100, 100, 100, "steel", 0, true);
        var project = new com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject(
                "frame-expansion", null, "sol", "earth",
                com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_STATION_FRAME_EXPANSION,
                0, 80, "terran", Map.of("steel", 3_000.0, "formed_ship_structure", 6_000.0), Map.of(),
                "Research orbital", OrbitalStation.OWNERSHIP_PUBLIC_STATE, station.id(), null,
                57, "steel", 0, 0, false);
        initial = initial.toBuilder().orbitalStations(List.of(station))
                .constructionProjects(List.of(project)).build();
        var baselineState = state(1_000L).toBuilder().orbitalStations(List.of(station)).build();
        var baseline = new MarketDemandProcessor().refresh(baselineState, DataModelLoader.loadRaces()).stream()
                .filter(hub -> "earth".equals(hub.entityId())).findFirst().orElseThrow();

        var planetaryMarket = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).stream()
                .filter(hub -> "earth".equals(hub.entityId())).findFirst().orElseThrow();

        assertEquals(100.0, planetaryMarket.activeOrders().get("steel").demandKg()
                - baseline.activeOrders().get("steel").demandKg(), 1e-9);
        assertTrue(planetaryMarket.activeOrders().get("formed_ship_structure").demandKg()
                - baseline.activeOrders().get("formed_ship_structure").demandKg() >= 200.0);
        assertTrue(initial.commercialHubs().stream().noneMatch(hub -> station.id().equals(hub.entityId())),
                "The opening orbital should remain without a market hub");
    }

    @Test
    void residentialBuildingsCreateLocalMaterialReplacementDemand() throws IOException {
        var materials = new com.spaceconquest.engine.industry.OreInventory(List.of(
                new com.spaceconquest.engine.industry.OreLot("steel", "housing", 1_000,
                        com.spaceconquest.engine.industry.OreAssay.standard("steel"))));
        var installedMaterials = new com.spaceconquest.engine.industry.OreInventory(List.of(
                new com.spaceconquest.engine.industry.OreLot("steel", "installed-housing", 500,
                        com.spaceconquest.engine.industry.OreAssay.standard("steel"))));
        var housing = new com.spaceconquest.engine.economy.ResidentialHousing(-1, 100, 100,
                Map.of(), Map.of(), materials, installedMaterials, com.spaceconquest.engine.industry.OreInventory.empty(), Map.of());
        var sheet = com.spaceconquest.engine.economy.PlanetaryBalanceSheet.createEmpty("earth", "sol", "terran")
                .withResidentialHousing(housing);
        var baseline = state(1_000L);
        double baselineDemand = new MarketDemandProcessor().refresh(baseline, DataModelLoader.loadRaces())
                .getFirst().activeOrders().get("steel").demandKg();
        var initial = baseline.toBuilder().planetaryBalanceSheets(List.of(sheet)).build();

        var hub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();

        assertEquals(500 * com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.residentialHousingAnnualReplacementFraction() / com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.daysPerYear(),
                hub.activeOrders().get("steel").demandKg() - baselineDemand, 1e-9);
    }

    @Test
    void everyCatalogMaterialReceivesLocalStockpileDemand() throws IOException {
        var hub = new MarketDemandProcessor().refresh(state(1_000L), DataModelLoader.loadRaces()).getFirst();
        for (var material : DataModelLoader.loadMaterials()) {
            var order = hub.activeOrders().get(material.id());
            assertTrue(order != null && order.demandKg() > 0,
                    "The local stockpile should request " + material.id());
        }
    }

    @Test
    void suppliersUseTheSameStockTargetWhenMarketRefillDemandChanges() throws IOException {
        var initial = state(1_000L);
        var originalHub = initial.commercialHubs().getFirst();
        var lowStockOrders = new java.util.HashMap<>(originalHub.activeOrders());
        var lowStockSeedOrder = lowStockOrders.get("food_matrix");
        lowStockOrders.put("food_matrix", new MarketOrder("food_matrix", 1.0,
                lowStockSeedOrder.demandKg(), lowStockSeedOrder.pricePerKg(), lowStockSeedOrder.shortcomingScore()));
        var fullStockOrders = new java.util.HashMap<>(originalHub.activeOrders());
        var fullStockSeedOrder = fullStockOrders.get("food_matrix");
        fullStockOrders.put("food_matrix", new MarketOrder("food_matrix", 1_000_000.0,
                fullStockSeedOrder.demandKg(), fullStockSeedOrder.pricePerKg(), fullStockSeedOrder.shortcomingScore()));
        var lowStockHub = originalHub.withInventory(initial.turn(), originalHub.currentStoredWeightKg(), lowStockOrders);
        var fullStockHub = originalHub.withInventory(initial.turn(), originalHub.currentStoredWeightKg(), fullStockOrders);

        var processor = new MarketDemandProcessor();
        var lowStockOrder = processor.refresh(initial.withCommercialHubs(List.of(lowStockHub)),
                DataModelLoader.loadRaces()).getFirst().activeOrders().get("food_matrix");
        var fullStockOrder = processor.refresh(initial.withCommercialHubs(List.of(fullStockHub)),
                DataModelLoader.loadRaces()).getFirst().activeOrders().get("food_matrix");
        double lowStockTarget = MarketStockpilePolicy.targetStockKg(lowStockOrder);
        double fullStockTarget = MarketStockpilePolicy.targetStockKg(fullStockOrder);

        assertTrue(lowStockTarget > 1.0);
        assertEquals(lowStockTarget, fullStockTarget, 1e-9,
                "A market's refill signal should not inflate the target as stock is rebuilt");
        assertTrue(lowStockOrder.supplyKg() < lowStockTarget,
                "A supplier should see a refill need from the first turn");
        assertTrue(fullStockOrder.supplyKg() > fullStockTarget,
                "An already stocked market should not trigger excess production");
    }

    @Test
    void animalFoodBaselinePriceCoversItsFeedConversionCost() {
        assertEquals(8.0, MarketProcessor.basePricePerKg("animal_source_food"), 1e-9);
    }

    @Test
    void meetingTheLocalStockpileTargetClearsItsRefillDemand() throws IOException {
        var initial = state(1_000L);
        var processor = new MarketDemandProcessor();
        var hub = processor.refresh(initial, DataModelLoader.loadRaces()).getFirst();
        var old = hub.activeOrders().get("recycled_polyethylene");
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("recycled_polyethylene", new MarketOrder("recycled_polyethylene", 100,
                old.demandKg(), old.pricePerKg(), old.shortcomingScore()));
        var stockedHub = hub.withInventory(initial.turn(), hub.currentStoredWeightKg() + 100, orders);
        var stockedState = initial.withCommercialHubs(List.of(stockedHub));

        var replenished = processor.refresh(stockedState, DataModelLoader.loadRaces()).getFirst();

        assertEquals(0.0, replenished.activeOrders().get("recycled_polyethylene").demandKg());
    }

    @Test
    void unchangedDemandRefreshReusesHubAndOrderSnapshot() throws IOException {
        var state = state(1_000L);
        var races = DataModelLoader.loadRaces();
        var processor = new MarketDemandProcessor();
        var first = processor.refresh(state, races).getFirst();

        var repeated = processor.refresh(state.withCommercialHubs(List.of(first)), races).getFirst();

        assertSame(first, repeated);
        assertSame(first.activeOrders(), repeated.activeOrders());
    }

    @Test
    void photovoltaicRecoveryAndManufacturingFeedAutomaticLocalStockpileDemand() throws IOException {
        var base = state(1_000L);
        var old = base.empires().getFirst();
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), 1e8, 0,
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(), known, List.of());
        var applications = List.of("photovoltaic_panel_recycling", "photovoltaic_cell_silicon_purification",
                "photovoltaic_aluminum_hydroxide_calcination", "photovoltaic_silver_chloride_reduction",
                "photovoltaic_lead_oxide_reduction", "photovoltaic_zinc_chloride_electrolysis",
                "solar_panel_manufacturing", "aluminum_refining", "lead_refining", "glass_cullet_remelting",
                "aluminum_scrap_refining", "copper_scrap_refining", "polyethylene_recycling");
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        for (String applicationId : applications) {
            var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(applicationId);
            if (definition == null) continue;
            var generation = definition.generation(1);
            knowledge = knowledge.learn(owner.id(), applicationId, 1);
            for (var requirement : generation.productRequirements().entrySet())
                knowledge = knowledge.learn(owner.id(), requirement.getKey(), requirement.getValue());
        }
        var facilities = new java.util.ArrayList<IndustrialFacility>();
        int index = 0;
        for (String applicationId : applications) {
            facilities.add(com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                    new IndustrialFacility("pv-factory-" + index++, "earth", applicationId, owner.id(),
                            IndustrialFacility.PUBLIC_STATE, 1, 100, "industrial_worker", false, 0)));
        }
        var state = base.toBuilder().empires(List.of(owner)).industrialFacilities(facilities)
                .developmentKnowledge(knowledge).build();
        var hub = new MarketDemandProcessor().refresh(state, DataModelLoader.loadRaces()).getFirst();

        for (String material : List.of("used_photovoltaic_panel_stock", "photovoltaic_cell_recyclate", "silicon",
                "aluminum_hydroxide", "silver_chloride", "lead_oxide", "zinc_chloride", "glass_cullet",
                "aluminum_scrap", "copper_scrap", "polyethylene_scrap")) {
            assertTrue(hub.activeOrders().get(material).demandKg() > 0,
                    material + " should have demand from a local downstream process");
        }
        var readyState = state.withCommercialHubs(List.of(hub));
        for (int facilityIndex = 0; facilityIndex < 6; facilityIndex++) {
            var facility = facilities.get(facilityIndex);
            assertTrue(com.spaceconquest.engine.industry.FactoryStaffing.replenishmentBatches(readyState, facility,
                    com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(facility.applicationId()), hub) > 0,
                    facility.applicationId() + " should schedule from a locally demanded primary output");
        }
    }

    @Test
    void photovoltaicRecoveryMaterialsFlowThroughNormalMarketAndProductionPhases() throws IOException {
        var base = state(1_000L);
        var old = base.empires().getFirst();
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), 1e12, 0,
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(), known, List.of());
        var applications = List.of("photovoltaic_panel_recycling", "photovoltaic_cell_silicon_purification",
                "photovoltaic_aluminum_hydroxide_calcination", "photovoltaic_silver_chloride_reduction",
                "photovoltaic_lead_oxide_reduction", "photovoltaic_zinc_chloride_electrolysis",
                "solar_panel_manufacturing", "aluminum_refining", "lead_refining", "glass_cullet_remelting",
                "aluminum_scrap_refining", "copper_scrap_refining", "polyethylene_recycling");
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        for (String applicationId : applications) {
            var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(applicationId);
            if (definition == null) continue;
            var generation = definition.generation(1);
            knowledge = knowledge.learn(owner.id(), applicationId, 1);
            for (var requirement : generation.productRequirements().entrySet())
                knowledge = knowledge.learn(owner.id(), requirement.getKey(), requirement.getValue());
        }
        var facilities = new java.util.ArrayList<IndustrialFacility>();
        var workers = new java.util.HashMap<String, Integer>();
        int index = 0;
        for (String applicationId : applications) {
            int staff = applicationId.equals("solar_panel_manufacturing")
                    || applicationId.equals("polyethylene_recycling") ? 1_000 : 100;
            var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                    new IndustrialFacility("pv-chain-" + index++, "earth", applicationId, owner.id(),
                            IndustrialFacility.PUBLIC_STATE, 1, staff, "industrial_worker", false, 0));
            facilities.add(facility);
            workers.put(facility.id(), staff);
        }
        var stock = Map.ofEntries(Map.entry("used_photovoltaic_panel_stock", 1_000.0),
                Map.entry("caustic_soda", 302.0), Map.entry("nitric_acid", 10.0),
                Map.entry("purified_phosphoric_acid", 10.0), Map.entry("hydrochloric_acid", 5.25),
                Map.entry("refined_zinc", 230.0), Map.entry("carbon_monoxide_gas", 125.44),
                Map.entry("industrial_glass", 1_500.0), Map.entry("refined_aluminum", 300.0),
                Map.entry("polyethylene", 200.0), Map.entry("silicon", 70.0),
                Map.entry("refined_copper", 70.0), Map.entry("silver", 2.0),
                Map.entry("refined_lead", 1.0), Map.entry("purified_water", 2.0));
        var orders = new java.util.HashMap<String, MarketOrder>();
        stock.forEach((material, kg) -> orders.put(material, new MarketOrder(material, kg, 0,
                com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(material), 0)));
        double storedKg = stock.values().stream().mapToDouble(Double::doubleValue).sum();
        var hub = new CommercialHub("hub_earth", "earth", 0, 1_000_000, storedKg, 15, orders);
        var initial = base.toBuilder().empires(List.of(owner)).industrialFacilities(facilities)
                .developmentKnowledge(knowledge).commercialHubs(List.of(hub))
                .industryAccounts(facilities.stream().map(facility ->
                        com.spaceconquest.engine.industry.IndustryAccount.empty(facility.id()).withOperatingCash(1e9)).toList())
                .marketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount("hub_earth", 1e12))).build();
        var market = new MarketDemandProcessor();
        var pvHub = market.refresh(initial, DataModelLoader.loadRaces()).getFirst();
        assertTrue(pvHub.activeOrders().get("photovoltaic_panel_stock").demandKg() > 0,
                "The general stockpile should request photovoltaic panels without a dedicated buyer");
        assertTrue(pvHub.activeOrders().get("recycled_polyethylene").demandKg() > 0,
                "The general stockpile should request recycled polyethylene without a dedicated buyer");
        initial = initial.withCommercialHubs(List.of(pvHub));
        var processor = new com.spaceconquest.engine.industry.IndustryMarketProcessor();
        Map<String, Map<String, Double>> produced = new java.util.HashMap<>();
        double totalInputRestockCost = 0.0;
        var races = DataModelLoader.loadRaces();
        for (int day = 0; day < 10; day++) {
            initial = initial.withCommercialHubs(market.refresh(initial, races));
            var restocked = processor.replenishInputs(initial, workers, null);
            totalInputRestockCost += restocked.industryAccounts().stream()
                    .mapToDouble(com.spaceconquest.engine.industry.IndustryAccount::inputCostsCredits).sum();
            initial = withRestockedInputs(initial, restocked);
            var result = processor.process(initial, workers, Map.of());
            result.industryAccounts().forEach(account -> account.producedKg().forEach((material, kg) ->
                    produced.computeIfAbsent(account.facilityId(), ignored -> new java.util.HashMap<>())
                            .merge(material, kg, Double::sum)));
            initial = withProductionResult(initial, result);
        }
        var primaryOutputs = List.of("photovoltaic_cell_recyclate", "silicon", "alumina", "silver",
                "lead_bullion", "refined_zinc");
        for (int facilityIndex = 0; facilityIndex < primaryOutputs.size(); facilityIndex++) {
            var facility = facilities.get(facilityIndex);
            assertTrue(produced.getOrDefault(facility.id(), Map.of())
                            .getOrDefault(primaryOutputs.get(facilityIndex), 0.0) > 0,
                    facility.applicationId() + " should produce after its market inputs are replenished");
        }
        var panelFacility = facilities.get(6);
        assertTrue(produced.getOrDefault(panelFacility.id(), Map.of())
                        .getOrDefault("photovoltaic_panel_stock", 0.0) > 0,
                "The local construction buyer should activate panel production");
        var recycledOutputs = Map.of("glass_cullet_remelting", "industrial_glass",
                "aluminum_scrap_refining", "refined_aluminum", "copper_scrap_refining", "refined_copper",
                "polyethylene_recycling", "recycled_polyethylene");
        for (int facilityIndex = 9; facilityIndex < applications.size(); facilityIndex++) {
            var facility = facilities.get(facilityIndex);
            String output = recycledOutputs.get(facility.applicationId());
            assertTrue(produced.getOrDefault(facility.id(), Map.of()).getOrDefault(output, 0.0) > 0,
                    facility.applicationId() + " should consume recovered panel scrap and produce " + output);
        }
        assertTrue(totalInputRestockCost > 0,
                "Input replenishment should record input costs on the consuming facilities");
    }

    private GameState withRestockedInputs(GameState state,
            com.spaceconquest.engine.industry.IndustryMarketProcessor.TurnResult result) {
        return state.toBuilder().empires(result.empires()).corporations(result.corporations())
                .commercialHubs(result.hubs()).marketAccounts(result.marketAccounts())
                .industryAccounts(result.industryAccounts()).businessLedger(result.businessLedger()).build();
    }

    private GameState withProductionResult(GameState state,
            com.spaceconquest.engine.industry.IndustryMarketProcessor.TurnResult result) {
        return state.toBuilder().empires(result.empires()).corporations(result.corporations())
                .commercialHubs(result.hubs()).marketAccounts(result.marketAccounts())
                .industryAccounts(result.industryAccounts()).businessLedger(result.businessLedger())
                .geologicalDeposits(result.deposits()).wildResourceStocks(result.wildResourceStocks()).build();
    }

    @Test
    void producingGoodsCreatesInputDemandWithoutInventingBuyersForItsOutputs() throws IOException {
        var base = state(1_000L); var old = base.empires().getFirst();
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), 1e8, 0,
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(), known, List.of());
        base = base.withEmpires(List.of(owner));
        var processor = new MarketDemandProcessor(); var races = DataModelLoader.loadRaces();
        var without = processor.refresh(base, races).getFirst();
        var farm = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("farm", "earth", "hydroponic_growth_arrays", "terran", "PUBLIC_STATE", 1, 4, "farmer", false, 0));
        var farmState = base.withIndustrialFacilities(List.of(farm)).toBuilder()
                .facilityMarketHubIds(Map.of(farm.id(), "hub_earth")).build();
        var producing = processor.refresh(farmState, races).getFirst();
        var farmUpkeep = com.spaceconquest.engine.industry.FacilityMaintenancePolicy.dailyMaterialRequirements(
                base, farm);
        for (String output : List.of("food_matrix", "oxygen_gas", "cultivation_residue", "harvested_crops"))
            assertTrue(producing.activeOrders().get(output).demandKg()
                            >= without.activeOrders().get(output).demandKg(),
                    output + " demand should not fall when a farm is added; upkeep="
                            + farmUpkeep.getOrDefault(output, 0.0));
        assertTrue(producing.activeOrders().get("carbon_dioxide_gas").demandKg() > 0);
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("processor", "earth", "food_processing", "terran", "PUBLIC_STATE", 1, 10, "industrial_worker", false, 0));
        var foodProcessingState = base.withIndustrialFacilities(List.of(farm, factory)).toBuilder()
                .facilityMarketHubIds(Map.of(farm.id(), "hub_earth", factory.id(), "hub_earth")).build();
        var buying = processor.refresh(foodProcessingState, races).getFirst();
        assertTrue(buying.activeOrders().get("harvested_crops").demandKg() > 0);
        assertTrue(buying.activeOrders().get("food_matrix").demandKg()
                >= producing.activeOrders().get("food_matrix").demandKg());
        var fineFoodFactory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("fine_food_factory", "earth", "fine_food_preparation", "terran",
                        "PUBLIC_STATE", 1, 10, "industrial_worker", false, 0));
        var outputOrders = new java.util.HashMap<>(foodProcessingState.commercialHubs().getFirst().activeOrders());
        outputOrders.put("fine_food", new MarketOrder("fine_food", 0, 1_000, 8, 0));
        var foodInputHub = foodProcessingState.commercialHubs().getFirst().withInventory(
                base.turn(), foodProcessingState.commercialHubs().getFirst().currentStoredWeightKg(), outputOrders);
        var allFoodFacilities = foodProcessingState.withIndustrialFacilities(List.of(farm, factory, fineFoodFactory))
                .toBuilder().commercialHubs(List.of(foodInputHub))
                .facilityMarketHubIds(Map.of(farm.id(), "hub_earth", factory.id(), "hub_earth",
                        fineFoodFactory.id(), "hub_earth")).build();
        var dualUseFood = processor.refresh(allFoodFacilities, races).getFirst();
        assertTrue(dualUseFood.activeOrders().get("food_matrix").demandKg()
                        > buying.activeOrders().get("food_matrix").demandKg(),
                "Household food demand and fine-food factory input demand should share the food-matrix order");
    }

    @Test
    void productionInputDemandGoesOnlyToTheAssignedHubOnASharedBody() throws IOException {
        var base = state(1_000L);
        var previousOwner = base.empires().getFirst();
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var owner = new Empire(previousOwner.id(), previousOwner.name(), previousOwner.raceId(),
                previousOwner.societyStructure(), 1e8, 0, previousOwner.controlledSystemIds(),
                previousOwner.ministries(), previousOwner.systemGovernorAssignments(), known, List.of());
        var first = new CommercialHub("market_a", "earth", 0.05, 1_000_000, 0, 15,
                Map.of("food_matrix", new MarketOrder("food_matrix", 0, 100, 2, 0)));
        var second = new CommercialHub("market_b", "earth", 0.05, 1_000_000, 150, 15, Map.of());
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("food_factory", "earth", "food_processing", owner.id(),
                        IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
        var baseline = base.toBuilder().empires(List.of(owner)).commercialHubs(List.of(first, second)).build();
        var withFactory = baseline.withIndustrialFacilities(List.of(factory)).toBuilder()
                .facilityMarketHubIds(Map.of(factory.id(), first.id())).build();
        var processor = new MarketDemandProcessor();
        var races = DataModelLoader.loadRaces();
        var withoutDemand = processor.refresh(baseline, races);
        var withDemand = processor.refresh(withFactory, races);

        assertTrue(withDemand.getFirst().activeOrders().get("harvested_crops").demandKg()
                > withoutDemand.getFirst().activeOrders().get("harvested_crops").demandKg());
        assertEquals(withoutDemand.get(1).activeOrders().get("harvested_crops").demandKg(),
                withDemand.get(1).activeOrders().get("harvested_crops").demandKg());
    }

    @Test
    void populationGrowthChangesFoodAndConsumerDemandAndMarketShortage() throws IOException {
        MarketDemandProcessor demand = new MarketDemandProcessor();
        GameState initial = state(1_000L);
        CommercialHub first = demand.refresh(initial, DataModelLoader.loadRaces()).getFirst();
        CommercialHub grown = demand.refresh(state(2_000L), DataModelLoader.loadRaces()).getFirst();

        assertTrue(grown.activeOrders().get("food_matrix").demandKg()
                > first.activeOrders().get("food_matrix").demandKg());
        assertTrue(first.activeOrders().get("food_matrix").demandKg() > 100.0);
        assertTrue(grown.activeOrders().get("consumer_goods").demandKg() > 10.0);
        double firstPrice = new MarketProcessor().updateHub(first).activeOrders()
                .get("food_matrix").pricePerKg();
        double grownPrice = new MarketProcessor().updateHub(grown).activeOrders()
                .get("food_matrix").pricePerKg();
        assertTrue(grownPrice > firstPrice);
    }

    @Test
    void operatingReactorsCreateDemandForFuelTheyBuy() throws IOException {
        GameState base = state(1_000L);
        Empire old = base.empires().getFirst();
        Empire researched = new Empire(old.id(), old.name(), old.raceId(),
                old.societyStructure(), old.treasuryCredits(), old.corporateTaxRate(),
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(),
                List.of("electricity", "industrial_production", "nuclear_fission", "nuclear_power_app"), old.activeShipDesignIds());
        IndustrialFacility reactor = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("reactor", "earth",
                "nuclear_power_app", old.id(), IndustrialFacility.PUBLIC_STATE,
                1, 100, "technician", false, 0.0));
        GameState fueled = base.toBuilder().empires(List.of(researched))
                .industrialFacilities(List.of(reactor)).build();
        CommercialHub hub = new MarketDemandProcessor().refresh(fueled,
                DataModelLoader.loadRaces()).getFirst();
        assertTrue(hub.activeOrders().get("refined_uranium").demandKg() > 0);
    }

    @Test
    void woodChipDemandCombinesPowerGenerationAndMaterialProcessing() throws IOException {
        var initial = withProductionOutputDemand(state(1_000L),
                List.of("wood_chip_preparation", "silicon_refining", "cellulose_pulp_preparation"));
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var old = initial.empires().getFirst();
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), old.treasuryCredits(),
                old.corporateTaxRate(), old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(),
                known, old.activeShipDesignIds());
        var powerPlant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "biomass_plant", "earth", "wood_chip_biomass_power", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 25, "technician", false, 0));
        var siliconFactory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "silicon_plant", "earth", "silicon_refining", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var pulpFactory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "pulp_plant", "earth", "cellulose_pulp_preparation", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var populated = initial.toBuilder().empires(List.of(owner))
                .industrialFacilities(List.of(powerPlant, siliconFactory, pulpFactory)).build();

        var demandProcessor = new MarketDemandProcessor();
        var baseline = demandProcessor.refresh(initial, DataModelLoader.loadRaces()).getFirst()
                .activeOrders().get("wood_chips").demandKg();
        var hub = demandProcessor.refresh(populated, DataModelLoader.loadRaces()).getFirst();
        double expected = baseline;
        for (var facility : List.of(powerPlant, siliconFactory, pulpFactory)) {
            var isolated = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(facility)).build();
            double contribution = demandProcessor.refresh(isolated, DataModelLoader.loadRaces()).getFirst()
                    .activeOrders().get("wood_chips").demandKg() - baseline;
            assertTrue(contribution > 0, facility.applicationId() + " should create local chip demand");
            expected += contribution;
        }
        assertEquals(expected, hub.activeOrders().get("wood_chips").demandKg(), 10.0);
    }

    @Test
    void higherTimberPricesShiftChipPreparationDemandToAgriculturalBiomass() throws IOException {
        var initial = withProductionOutputDemand(state(1_000L), List.of("wood_chip_preparation"));
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var old = initial.empires().getFirst();
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), old.treasuryCredits(),
                old.corporateTaxRate(), old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(),
                known, old.activeShipDesignIds());
        var chipper = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "chipper", "earth", "wood_chip_preparation", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var chipperState = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(chipper)).build();
        var lowTimberPrice = hubWithChipFeedPrices(initial.commercialHubs().getFirst(), 10, 0.1);
        var highTimberPrice = hubWithChipFeedPrices(initial.commercialHubs().getFirst(), 0.1, 10);
        var processor = new MarketDemandProcessor();
        var cheapTimber = processor.refresh(chipperState.withCommercialHubs(List.of(lowTimberPrice)),
                DataModelLoader.loadRaces()).getFirst();
        var expensiveTimber = processor.refresh(chipperState.withCommercialHubs(List.of(highTimberPrice)),
                DataModelLoader.loadRaces()).getFirst();

        double timberDemandChange = cheapTimber.activeOrders().get("sawn_timber").demandKg()
                - expensiveTimber.activeOrders().get("sawn_timber").demandKg();
        double biomassDemandChange = cheapTimber.activeOrders().get("agricultural_biomass").demandKg()
                - expensiveTimber.activeOrders().get("agricultural_biomass").demandKg();
        assertTrue(timberDemandChange > 0);
        assertTrue(biomassDemandChange < 0);
    }

    @Test
    void dailyDemandForecastUsesPricesAfterTheMarketAdjustment() throws IOException {
        var initial = withProductionOutputDemand(state(1_000L), List.of("wood_chip_preparation"));
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var oldOwner = initial.empires().getFirst();
        var owner = new Empire(oldOwner.id(), oldOwner.name(), oldOwner.raceId(), oldOwner.societyStructure(),
                oldOwner.treasuryCredits(), oldOwner.corporateTaxRate(), oldOwner.controlledSystemIds(),
                oldOwner.ministries(), oldOwner.systemGovernorAssignments(), known, oldOwner.activeShipDesignIds());
        var chipper = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "chipper", "earth", "wood_chip_preparation", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var processor = new MarketDemandProcessor();
        var races = DataModelLoader.loadRaces();
        var startingHub = hubWithChipFeedPrices(initial.commercialHubs().getFirst(), 10, 0.1);
        var productionState = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(chipper))
                .commercialHubs(List.of(startingHub)).build();

        var priorPriceDemand = processor.refresh(productionState, races);
        var repriced = new MarketProcessor().updateCommercialHubs(productionState, priorPriceDemand);
        var repricedState = productionState.withCommercialHubs(repriced);
        var currentDemand = processor.refresh(repricedState, races).getFirst();
        var baselineDemand = processor.refresh(initial.withCommercialHubs(repriced), races).getFirst();
        var currentRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.forFacility(repricedState, chipper);

        String selectedInput = currentRecipe.inputsKg().keySet().iterator().next();
        String alternateInput = selectedInput.equals("agricultural_biomass") ? "sawn_timber" : "agricultural_biomass";
        assertTrue(currentDemand.activeOrders().get(selectedInput).demandKg()
                > baselineDemand.activeOrders().get(selectedInput).demandKg());
        assertEquals(baselineDemand.activeOrders().get(alternateInput).demandKg(),
                currentDemand.activeOrders().get(alternateInput).demandKg(), 1e-6);
    }

    @Test
    void higherPricesReduceForecastDemandWithEssentialsLessElasticThanLuxuryGoods() throws IOException {
        var initial = state(1_000L);
        var baselineHub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();
        var orders = new java.util.HashMap<>(baselineHub.activeOrders());
        for (String resource : List.of("food_matrix", "luxury_goods")) {
            var old = orders.get(resource);
            double reference = Math.max(MarketProcessor.basePricePerKg(resource),
                    old == null ? 0 : old.pricePerKg());
            orders.put(resource, new MarketOrder(resource, old == null ? 0 : old.supplyKg(),
                    old == null ? 0 : old.demandKg(), reference * 2, old == null ? 0 : old.shortcomingScore()));
        }
        var expensiveHub = baselineHub.withInventory(initial.turn(), baselineHub.currentStoredWeightKg(), orders);
        var expensiveState = initial.withCommercialHubs(List.of(expensiveHub));
        var expensiveDemand = new MarketDemandProcessor().refresh(expensiveState, DataModelLoader.loadRaces()).getFirst();

        double foodDemand = baselineHub.activeOrders().get("food_matrix").demandKg();
        double waterDemand = baselineHub.activeOrders().get("purified_water").demandKg();
        double luxuryDemand = baselineHub.activeOrders().get("luxury_goods").demandKg();
        double expensiveFoodDemand = expensiveDemand.activeOrders().get("food_matrix").demandKg();
        double expensiveWaterDemand = expensiveDemand.activeOrders().get("purified_water").demandKg();
        double expensiveLuxuryDemand = expensiveDemand.activeOrders().get("luxury_goods").demandKg();

        assertTrue(foodDemand > 0);
        assertTrue(luxuryDemand > 0);
        assertEquals(foodDemand, expensiveFoodDemand, 1e-7);
        assertEquals(waterDemand, expensiveWaterDemand, 1e-7);
        assertTrue(expensiveLuxuryDemand < luxuryDemand);
        assertTrue(expensiveLuxuryDemand / luxuryDemand < expensiveFoodDemand / foodDemand);
    }

    @Test
    void householdDemandResponseRespectsConfiguredFloorAndCeiling() {
        var policy = MarketDemandPriceResponsePolicy.current();
        double referencePrice = MarketProcessor.basePricePerKg("luxury_goods");
        var expensive = new CommercialHub("hub", "body", 0, 0, 0, 0,
                Map.of("luxury_goods", new MarketOrder("luxury_goods", 0, 0,
                        referencePrice * 100, 0)));
        var subsidized = new CommercialHub("hub", "body", 0, 0, 0, 0,
                Map.of("luxury_goods", new MarketOrder("luxury_goods", 0, 0,
                        referencePrice * .01, 0)));

        assertEquals(25, policy.adjustedDemand("luxury_goods", 100, expensive), 1e-9);
        assertEquals(200, policy.adjustedDemand("luxury_goods", 100, subsidized), 1e-9);
    }

    private CommercialHub hubWithChipFeedPrices(CommercialHub template, double biomassPrice, double timberPrice) {
        var orders = new java.util.HashMap<>(template.activeOrders());
        orders.put("agricultural_biomass", new MarketOrder("agricultural_biomass", 40_000, 0, biomassPrice, 0));
        orders.put("sawn_timber", new MarketOrder("sawn_timber", 40_000, 0, timberPrice, 0));
        return template.withInventory(0, 80_000, orders);
    }

    @Test
    void shipsAtAHubCreatePropellantAndReactorReplenishmentDemand() throws IOException {
        ShipDesign design = new ShipDesign("fission", "Thermal ship", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_fission_thruster"),
                "steel", 0, 10_000, 1_000, 300, 0, 1, 0, 850_000, true, false);
        ShipInstance ship = new ShipInstance("ship", design.id(), "terran",
                100, 0, 0, Map.of());
        Fleet fleet = new Fleet("fleet", "Fleet", "terran", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.orbit("earth")));
        GameState state = state(1_000L).toBuilder().shipDesigns(List.of(design))
                .fleets(List.of(fleet)).build();
        CommercialHub hub = new MarketDemandProcessor().refresh(state,
                DataModelLoader.loadRaces()).getFirst();
        assertTrue(hub.activeOrders().get("hydrogen_gas").demandKg() > 0);
        assertTrue(hub.activeOrders().get("refined_uranium").demandKg() > 0.01);
        ShipInstance thorium = new ShipInstance("ship", design.id(), "terran",
                100, 0, 100, Map.of("refined_thorium", 0.12));
        GameState usingThorium = state.withFleets(List.of(fleet.withShips(List.of(thorium))));
        CommercialHub preferred = new MarketDemandProcessor().refresh(usingThorium,
                DataModelLoader.loadRaces()).getFirst();
        assertTrue(preferred.activeOrders().get("refined_thorium").demandKg() > 0.0);
    }

    @Test
    void stationResidentsCreateOrbitalConsumerDemand() throws IOException {
        GameState initial = state(1_000L);
        StationModule habitation = new StationModule("hab", "Habitation", StationModule.TYPE_HABITATION,
                6, 12_000, 30, 0, Map.of(), "technician", 3, true);
        OrbitalStation station = new OrbitalStation("station", "Orbital home", "sol", "earth",
                "terran", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(habitation),
                Map.of(), 0, 30, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population("human", Map.of(25, 200L))));
        CommercialHub orbitalHub = new CommercialHub("hub_station", station.id(), 0.05,
                50_000, 10_000, 10, Map.of());
        GameState populated = initial.toBuilder().orbitalStations(List.of(station))
                .commercialHubs(List.of(initial.commercialHubs().getFirst(), orbitalHub)).build();

        CommercialHub demand = new MarketDemandProcessor().refresh(populated,
                DataModelLoader.loadRaces()).stream().filter(hub -> "hub_station".equals(hub.id()))
                .findFirst().orElseThrow();
        assertTrue(demand.activeOrders().get("food_matrix").demandKg() > 0.0);
        assertTrue(demand.activeOrders().get("consumer_goods").demandKg() > 0.0);
        assertTrue(demand.activeOrders().get("refined_iron").demandKg() > 0.0);
    }

    @Test
    void householdFoodPantryOffsetsDirectMarketDemand() throws IOException {
        var initial = state(1_000L);
        var hub = initial.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        for (String food : List.of("food_matrix", "fine_food", "exclusive_food", "animal_source_food"))
            orders.put(food, new MarketOrder(food, 1_000_000.0, 0.0,
                    MarketProcessor.basePricePerKg(food), 0.0));
        double storedKg = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        initial = initial.withCommercialHubs(List.of(hub.withInventory(initial.turn(), storedKg, orders)));
        var artisan = new com.spaceconquest.engine.economy.HouseholdAccount("earth", "sol", "terran",
                "human", "artisan", 500, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                com.spaceconquest.engine.economy.HouseholdWellbeing.healthy(),
                com.spaceconquest.engine.economy.HouseholdEmployment.none(),
                com.spaceconquest.engine.economy.HouseholdDurables.empty());
        var emptyPantryState = initial.toBuilder().householdAccounts(List.of(artisan)).build();
        var stockedArtisan = artisan.withFoodPantry(new com.spaceconquest.engine.economy.HouseholdFoodPantry(
                Map.of("food_matrix", 10_000.0, "fine_food", 10_000.0,
                        "exclusive_food", 10_000.0, "animal_source_food", 10_000.0)));
        var stockedPantryState = initial.toBuilder().householdAccounts(List.of(stockedArtisan)).build();

        var withoutPantry = new MarketDemandProcessor().refresh(emptyPantryState,
                DataModelLoader.loadRaces()).getFirst();
        var withPantry = new MarketDemandProcessor().refresh(stockedPantryState,
                DataModelLoader.loadRaces()).getFirst();

        for (String food : List.of("food_matrix", "fine_food", "exclusive_food", "animal_source_food"))
            assertTrue(withPantry.activeOrders().get(food).demandKg()
                            < withoutPantry.activeOrders().get(food).demandKg(),
                    "Stored " + food + " should satisfy today's household demand before market purchases");
        assertEquals(withoutPantry.activeOrders().get("consumer_goods").demandKg(),
                withPantry.activeOrders().get("consumer_goods").demandKg(), 1e-9,
                "Food pantry stock should not change unrelated household demand");
    }

    @Test
    void stationMarketMirrorsAssayedOreFromPhysicalStorage() throws IOException {
        GameState initial = state(1_000L);
        var assay = new com.spaceconquest.engine.industry.OreAssay(Map.of("Cu", 70.0, "Fe", 30.0));
        var modules = List.of(
                new StationModule("storage", "Storage", StationModule.TYPE_STORAGE, 2, 0, 0, 0,
                        Map.of(), "", 0, true, 0, 0, 2_000, 0),
                new StationModule("hangar", "Cargo hangar", StationModule.TYPE_CIVILIAN_HANGAR, 2, 0, 0, 0,
                        Map.of(), "", 0, true, 0, 0, 1_000, 0),
                new StationModule("commerce", "Commercial hub", StationModule.TYPE_COMMERCE, 2, 0, 0, 0,
                        Map.of(), "", 0, true, 0, 0, 0, 0));
        var ore = new com.spaceconquest.engine.industry.OreInventory(List.of(
                new com.spaceconquest.engine.industry.OreLot("copper_ore", "belt-lot-1", 500, assay)));
        var station = new OrbitalStation("station", "Mining station", "sol", "belt", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, modules, Map.of(), 0, 0,
                100, 100, 100, 100, "steel", 0, true, List.of(), null, null,
                com.spaceconquest.engine.industry.OreInventory.empty(), Map.of()).addOre(ore);
        var stationHub = new CommercialHub("hub_station", station.id(), 0.05, 3_000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 0, 1, 0)));
        GameState stocked = initial.toBuilder().orbitalStations(List.of(station))
                .commercialHubs(List.of(initial.commercialHubs().getFirst(), stationHub)).build();

        CommercialHub refreshed = new MarketDemandProcessor().refresh(stocked,
                DataModelLoader.loadRaces()).stream().filter(hub -> hub.id().equals("hub_station"))
                .findFirst().orElseThrow();

        var order = refreshed.activeOrders().get("copper_ore");
        assertEquals(500, order.supplyKg(), 1e-9);
        assertTrue(order.oreInventory().assay("copper_ore", 500).sameComposition(assay));
        assertEquals(500, refreshed.currentStoredWeightKg(), 1e-9);
    }

    @Test
    void asteroidMiningFacilityReceivesAHubForItsExports() throws IOException {
        GameState initial = state(1_000L);
        SolarSystem oldSystem = initial.solarSystems().getFirst();
        AsteroidBelt belt = new AsteroidBelt("belt", "Outer belt", "", List.of("iron_ore"), List.of());
        SolarSystem system = new SolarSystem(oldSystem.id(), oldSystem.name(), oldSystem.description(),
                oldSystem.x(), oldSystem.y(), oldSystem.z(), oldSystem.sunMass(),
                oldSystem.sunDiameter(), oldSystem.sunColor(), oldSystem.planets(), List.of(belt));
        IndustrialFacility mine = new IndustrialFacility("belt_mine", "belt", "mining_outpost",
                "terran", IndustrialFacility.PUBLIC_STATE, 1, 100, "miner", false, 0.0);
        Empire old = initial.empires().getFirst();
        Empire researched = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(),
                old.treasuryCredits(), old.corporateTaxRate(), old.controlledSystemIds(),
                old.ministries(), old.systemGovernorAssignments(), List.of("industrial_production", "mining_outpost"),
                old.activeShipDesignIds());
        GameState mining = initial.toBuilder().solarSystems(List.of(system))
                .industrialFacilities(List.of(mine)).empires(List.of(researched)).build();

        CommercialHub beltHub = new MarketDemandProcessor().refresh(mining,
                DataModelLoader.loadRaces()).stream().filter(hub -> "belt".equals(hub.entityId()))
                .findFirst().orElseThrow();
        assertTrue(beltHub.activeOrders().get("iron_ore").demandKg() > 0.0,
                "The local market stockpile should create a baseline ore sink");
        assertTrue(beltHub.activeOrders().get("food_matrix").demandKg() > 0.0);
    }

    private GameState withProductionOutputDemand(GameState state, List<String> applications) {
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        for (String application : applications) {
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(application);
            recipe.outputsKg().keySet().forEach(material -> {
                var old = orders.get(material);
                double supply = old == null ? 0 : old.supplyKg();
                double price = old == null ? MarketProcessor.basePricePerKg(material) : old.pricePerKg();
                orders.put(material, new MarketOrder(material, supply, 1_000_000, price, 0));
            });
        }
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), stored, orders)));
    }

    private GameState state(long residents) {
        Population population = new Population("human", Map.of(25, residents));
        Planet planet = new Planet("earth", "Earth", "", 5.97e24, 9.81,
                149_600_000.0, 0.0, 12_742.0, "terrestrial", "nitrogen_oxygen",
                true, 0.71, List.of(), List.of(), List.of(population));
        SolarSystem system = new SolarSystem("sol", "Sol", "", 0.0, 0.0, 0.0,
                1.989e30, 1_392_700.0, "yellow", List.of(planet), List.of());
        Empire empire = new Empire("terran", "Terran", "human", "Individualist", 0.0,
                0.15, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        CommercialHub hub = new CommercialHub("hub_earth", "earth", 0.05, 1_000.0,
                150.0, 15.0, Map.of("food_matrix",
                new MarketOrder("food_matrix", 150.0, 1.0, 2.0, 0.0)));
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(empire))
                .commercialHubs(List.of(hub)).build();
    }
}
