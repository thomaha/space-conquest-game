package com.spaceconquest.control;

import com.spaceconquest.control.command.BuildDevelopedFactoryCommand;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.SpaceConquestEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContemporaryMachineToolStartupTest {
    @Test void openingMachineToolIndustrySuppliesOrbitalFactoryConstruction() throws java.io.IOException {
        var scenario = GameStartScenario.PRE_SPACE_FLIGHT;
        var engine = new SpaceConquestEngine(scenario);
        engine.applyGameState(new GalaxyGenerator(42).generateGameState(1, 0, scenario));
        var initial = engine.getGameState();
        var toolFactories = initial.industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("machine_tool_manufacturing")).toList();
        assertEquals(1, toolFactories.size(), "the funded opening-industry plan supplies one machine-tool factory");
        var toolFactory = toolFactories.getFirst();
        var metalworkingProducts = com.spaceconquest.engine.industry.MaterialGradePolicy.catalog().stream()
                .filter(material -> material.equipment() != null
                        && "metalworking".equals(material.equipment().type()))
                .map(com.spaceconquest.engine.Material::id).collect(java.util.stream.Collectors.toSet());
        double installedMetalworkingMaintenance = initial.industrialFacilities().stream()
                .mapToDouble(facility -> com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                        .dailyMaterialRequirements(initial, facility).entrySet().stream()
                        .filter(entry -> metalworkingProducts.contains(entry.getKey()))
                        .mapToDouble(java.util.Map.Entry::getValue).sum()).sum();
        var toolRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog
                .planForFacility(initial, toolFactory).recipe();
        double toolOutputPerBatch = toolRecipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double installedToolCapacity = com.spaceconquest.engine.industry.ProductionWork
                .nominalBatches(initial, toolFactory, toolRecipe) * toolOutputPerBatch;
        assertTrue(toolFactory.productionEquipment().parallelLines() > 1,
                "opening tool lines scale from the installed industrial maintenance footprint");
        assertTrue(installedToolCapacity >= installedMetalworkingMaintenance,
                "opening machine-tool capacity should cover installed equipment replacement demand: capacity="
                        + installedToolCapacity + ", maintenance=" + installedMetalworkingMaintenance
                        + ", lines=" + toolFactory.productionEquipment().parallelLines()
                        + ", workers=" + toolFactory.allocatedWorkers() + ", outputs=" + toolRecipe.outputsKg());
        var initialHub = initial.commercialHubs().stream()
                .filter(hub -> hub.entityId().equals(toolFactory.planetId())).findFirst().orElseThrow();
        assertTrue(com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE.equals(toolFactory.ownershipType()),
                "the strategic machine-tool factory uses the order-driven state-industry policy");

        com.spaceconquest.engine.industry.DevelopedFactory.Quote quote = null;
        var priceTrace = new StringBuilder();
        for (int day = 0; day < 10; day++) {
            engine.stepTurn();
            var state = engine.getGameState();
            var hub = state.commercialHubs().stream()
                    .filter(candidate -> candidate.entityId().equals(toolFactory.planetId())).findFirst().orElseThrow();
            var steel = hub.activeOrders().get("steel");
            priceTrace.append(state.turn()).append(':').append(steel.pricePerKg()).append('/')
                    .append(steel.supplyKg()).append('/').append(steel.demandKg()).append(' ');
            quote = new BuildDevelopedFactoryCommand("terran_confederation", toolFactory.planetId(),
                    "orbital_station_assembly", 1, 1, null).quote(state);
        }
        var dayTen = engine.getGameState();
        var localHub = dayTen.commercialHubs().stream()
                .filter(hub -> hub.entityId().equals(toolFactory.planetId())).findFirst().orElseThrow();
        var machineToolAccount = dayTen.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(toolFactory.id())).findFirst().orElseThrow();
        var powerGrid = dayTen.powerGrids().stream()
                .filter(grid -> grid.entityId().equals(toolFactory.planetId())).findFirst().orElse(null);
        var productionWork = com.spaceconquest.engine.industry.ProductionWork.quote(dayTen, toolFactory,
                toolFactory.allocatedWorkers());
        var facilityPlan = com.spaceconquest.engine.industry.IndustryRecipeCatalog.planForFacility(dayTen, toolFactory);
        var productionInputs = com.spaceconquest.engine.industry.MaterialGradePolicy.planMarketInputs(
                facilityPlan.recipe().inputsKg(), 1,
                com.spaceconquest.engine.industry.MaterialGradePolicy.marketStock(localHub),
                com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());
        var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(dayTen);
        double energyPrice = forecast.tariffs().getOrDefault(toolFactory.planetId(),
                com.spaceconquest.engine.industry.ElectricityPricingPolicy.current().openingReserveEstimateCreditsPerKwh());
        var steelOffers = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(dayTen, localHub,
                        energyPrice, forecast.productionEnergyKwh()).stream()
                .filter(offer -> offer.materialId().equals("steel"))
                .sorted(java.util.Comparator.comparingDouble(com.spaceconquest.engine.market.SupplyOffer::retailPricePerKg))
                .limit(3).toList();
        var toolMaintenance = dayTen.industrialFacilities().stream()
                .map(facility -> java.util.Map.entry(facility.id(),
                        com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                                .dailyMaterialRequirements(dayTen, facility).entrySet().stream()
                                .filter(entry -> entry.getKey().startsWith("metalworking_tools_"))
                                .mapToDouble(java.util.Map.Entry::getValue).sum()))
                .filter(entry -> entry.getValue() > 0)
                .sorted(java.util.Map.Entry.<String, Double>comparingByValue().reversed()).limit(5).toList();
        assertTrue(quote.valid(), quote.blocker() + "; market tools="
                + localHub.activeOrders().get("metalworking_tools_l1") + "; factory account=" + machineToolAccount
                + "; power grid=" + powerGrid + "; production work=" + productionWork
                + "; requested production kW=" + com.spaceconquest.engine.industry.ProductionWork.requestedKw(
                dayTen, toolFactory, toolFactory.allocatedWorkers(), facilityPlan)
                + "; input plan=" + productionInputs + "; steel order=" + localHub.activeOrders().get("steel")
                + "; copper order=" + localHub.activeOrders().get("refined_copper")
                + "; electricity price=" + energyPrice + "; cheapest steel offers=" + steelOffers
                + "; opening steel order=" + initialHub.activeOrders().get("steel")
                + "; biggest machine-tool maintenance bills=" + toolMaintenance
                + "; steel trace day:price/supply/demand=" + priceTrace);
        assertTrue(quote.materialsKg().getOrDefault("metalworking_tools_l1", 0.0) >= 500,
                "the quote must reserve the typed equipment needed for the orbital constructor factory");

        var build = new BuildDevelopedFactoryCommand("terran_confederation", toolFactory.planetId(),
                "orbital_station_assembly", 1, 1, null);
        assertTrue(build.validate(engine.getGameState()), "the funded opening economy can start construction");
        engine.applyGameState(build.apply(engine.getGameState()));
        boolean machineToolsProducedForConstructionDemand = false;
        for (int day = 0; day < 30 && engine.getGameState().expansionProjects().size() > 0; day++) {
            engine.stepTurn();
            var toolsAccount = engine.getGameState().industryAccounts().stream()
                    .filter(account -> account.facilityId().equals(toolFactory.id())).findFirst().orElseThrow();
            machineToolsProducedForConstructionDemand |= toolsAccount.producedKg()
                    .getOrDefault("metalworking_tools_l1", 0.0) > 0;
        }
        assertTrue(machineToolsProducedForConstructionDemand,
                "the machine-tool plant should refill actual construction demand from local stock");
        var completed = engine.getGameState().industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("orbital_station_assembly")
                        && facility.planetId().equals(toolFactory.planetId()) && facility.tier() > 0)
                .findFirst().orElseThrow(() -> new AssertionError("the constructor factory should finish construction"));
        assertTrue(completed.allocatedWorkers() > 0);
        for (int day = 0; day < 10; day++) engine.stepTurn();
        var state = engine.getGameState();
        var hub = state.commercialHubs().stream().filter(item -> item.entityId().equals(completed.planetId())).findFirst().orElseThrow();
        assertTrue(hub.activeOrders().get("mod_orbital_construction_module").supplyKg() >= 5000,
                "the contemporary market should stock one constructor package");
        var resupplyShip = state.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(ship -> ship.id().endsWith("orbital_resupply_craft")).findFirst().orElseThrow();
        var loadPackage = new com.spaceconquest.control.command.LoadOrbitalCargoCommand(resupplyShip.id(),
                completed.planetId(), "mod_orbital_construction_module", 5000);
        assertTrue(loadPackage.validate(state),
                "the resupply vessel docked at its staffed orbital can receive a local cargo order");
        var loaded = loadPackage.apply(state).fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(ship -> ship.id().equals(resupplyShip.id())).findFirst().orElseThrow();
        assertTrue(loaded.storedCargoKg().getOrDefault("mod_orbital_construction_module", 0.0) >= 5000);
    }
}
