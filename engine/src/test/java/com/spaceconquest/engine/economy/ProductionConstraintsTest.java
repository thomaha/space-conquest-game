package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ProductionConstraintsTest {
    @TempDir Path directory;
    @Test void simultaneousMeasuredConstraintsAreImmutableAndPersistWithTheOperatingDecision() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays"); var hub = state.commercialHubs().getFirst();
        var originalSystem = state.solarSystems().getFirst(); var originalPlanet = originalSystem.planets().getFirst();
        var housedPlanet = new com.spaceconquest.engine.Planet(originalPlanet.id(), originalPlanet.name(),
                originalPlanet.description(), originalPlanet.mass(), originalPlanet.gravity(), originalPlanet.distance(),
                originalPlanet.inclination(), originalPlanet.diameter(), originalPlanet.type(), "none",
                originalPlanet.hasLiquidWater(), originalPlanet.waterLevel(), originalPlanet.resources(),
                originalPlanet.moons(), originalPlanet.populations());
        var housedSystem = new com.spaceconquest.engine.SolarSystem(originalSystem.id(), originalSystem.name(),
                originalSystem.description(), originalSystem.x(), originalSystem.y(), originalSystem.z(),
                originalSystem.sunMass(), originalSystem.sunDiameter(), originalSystem.sunColor(),
                List.of(housedPlanet), originalSystem.asteroidBelts());
        state = state.toBuilder().solarSystems(List.of(housedSystem)).build();
        var orders = new HashMap<>(hub.activeOrders()); var carbon = orders.get("carbon_dioxide_gas");
        orders.put(carbon.resourceId(), new MarketOrder(carbon.resourceId(), 0, carbon.demandKg(), carbon.pricePerKg(), 0));
        var firm = state.corporations().getFirst();
        var poor = new Corporation(firm.id(), firm.name(), firm.empireId(), firm.headquartersEntityId(), firm.marketOrientation(), 0,
                firm.ownedFacilityIds(), firm.ownedShipIds(), firm.claimedVeinIds());
        var companies = new ArrayList<>(state.corporations()); companies.set(0, poor);
        state = state.toBuilder().corporations(companies).commercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(), 0,
                hub.currentStoredWeightKg(), hub.currentStoredWeightKg(), 10, orders))).build();
        var constraints = ProductionConstraints.inspect(state, state.industrialFacilities().getFirst(), new GridSupplyPricing.Forecast(Map.of("site", .5), Map.of()));
        assertTrue(constraints.stream().anyMatch(c -> c.kind().equals("Material") && c.resource().equals("carbon_dioxide_gas") && c.available() == 0));
        assertFalse(constraints.stream().anyMatch(c -> c.kind().equals("Electricity")), "Missing inputs must not masquerade as a grid shortage");
        var supplied = BusinessTestWorld.create("hydroponic_growth_arrays");
        assertTrue(ProductionConstraints.inspect(supplied, supplied.industrialFacilities().getFirst(),
                new GridSupplyPricing.Forecast(Map.of("site", .5), Map.of())).stream().anyMatch(c -> c.kind().equals("Electricity")));
        var suppliedFacility = supplied.industrialFacilities().getFirst();
        double plannedEnergy = ProductionWork.quote(supplied, suppliedFacility,
                suppliedFacility.allocatedWorkers()).energyKwh();
        var surplusAwareForecast = new GridSupplyPricing.Forecast(Map.of("site", .5),
                Map.of(suppliedFacility.id(), 0.0), Map.of(suppliedFacility.id(), plannedEnergy));
        assertFalse(ProductionConstraints.inspect(supplied, suppliedFacility, surplusAwareForecast).stream()
                .anyMatch(c -> c.kind().equals("Electricity")),
                "constraint reporting must use the same surplus-aware forecast as business staffing");
        assertTrue(constraints.stream().anyMatch(c -> c.kind().equals("Working capital")));
        assertTrue(constraints.stream().anyMatch(c -> c.kind().equals("Market storage")));
        assertThrows(UnsupportedOperationException.class, () -> constraints.clear());
        var plan = BusinessOperatingPlan.prepare(state);
        assertFalse(plan.businessLedger().operatingDecisions().get("producer").constraints().isEmpty());
        var saves = new SaveGameManager(directory); var file = directory.resolve("constraints.scsave").toFile();
        saves.save(file, plan, 1, GameClock.START_TIME.toString());
        assertEquals(plan.businessLedger(), saves.load(file).toGameState(plan.turn(), plan.status()).businessLedger());
        assertEquals(0, plan.corporations().getFirst().liquidCapitalReserves());
    }
    @Test void localLeadTimesIncludeParallelUpstreamStagesWithoutCreatingSupply() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays");
        var facilities = List.of(facility("ore", "mining_outpost"), facility("carbon", "carbon_mining"),
                facility("metal", "pyro_iron_smelting"), facility("steel", "alloy_steel"));
        String hubId = state.commercialHubs().getFirst().id();
        var producer = state.corporations().stream().filter(corporation -> corporation.id().equals("producer-owner"))
                .findFirst().orElseThrow();
        var expandedProducer = new Corporation(producer.id(), producer.name(), producer.empireId(),
                producer.headquartersEntityId(), producer.marketOrientation(), producer.liquidCapitalReserves(),
                facilities.stream().map(IndustrialFacility::id).toList(), producer.ownedShipIds(),
                producer.claimedVeinIds());
        state = state.toBuilder().industrialFacilities(facilities).facilityMarketHubIds(facilities.stream()
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, ignored -> hubId)))
                .corporations(state.corporations().stream().map(corporation ->
                        corporation.id().equals(producer.id()) ? expandedProducer : corporation).toList()).build();
        var times = SupplyLeadTimes.local(state, state.commercialHubs().getFirst());
        assertEquals(1, times.get("iron_ore"));
        assertEquals(2, times.get("pig_iron"));
        assertEquals(3, times.get("crude_steel"));
        assertEquals(2, times.get("carbon_dioxide_gas"),
                "The smelting stage produces carbon dioxide as a coproduct");
        assertTrue(state.geologicalDeposits().isEmpty());
        assertTrue(FacilitySupplyPricing.offers(state, state.commercialHubs().getFirst(), .02).isEmpty());
        var owner = state.empires().getFirst();
        var unknown = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                owner.treasuryCredits(), owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), List.of(), List.of())));
        assertTrue(SupplyLeadTimes.local(unknown, unknown.commercialHubs().getFirst()).isEmpty());
    }
    @Test void higherGradeLocalStockSatisfiesFactoryMaterialConstraints() throws Exception {
        var state = BusinessTestWorld.create("methalox_rocket_engines");
        var facility = state.industrialFacilities().getFirst();
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        var catalog = MaterialGradePolicy.catalog();
        var required = recipe.inputsKg().keySet().stream()
                .filter(id -> MaterialGradePolicy.qualifyingMaterialIds(id, catalog).size() > 1)
                .findFirst().orElseThrow();
        var qualifying = MaterialGradePolicy.qualifyingMaterialIds(required, catalog);
        String higherGrade = qualifying.getLast();
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        double need = recipe.inputsKg().get(required) * 100;
        var baseOrder = orders.get(required);
        orders.put(required, new MarketOrder(required, 0, baseOrder.demandKg(), baseOrder.pricePerKg(), 0));
        orders.put(higherGrade, new MarketOrder(higherGrade, need * 2, 0,
                com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(higherGrade), 0));
        state = state.withCommercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(),
                hub.transactionTariffRate(), hub.storageCapacityKg(), hub.currentStoredWeightKg() + need * 2,
                hub.logisticsRangeUnits(), orders)));

        var constraints = ProductionConstraints.inspect(state, facility,
                new GridSupplyPricing.Forecast(Map.of(), Map.of()));

        assertFalse(constraints.stream().anyMatch(constraint -> constraint.kind().equals("Material")
                && constraint.resource().equals(required)));
    }

    @Test void facilityInputBuffersSatisfyMaterialConstraintsWhenHubStockIsEmpty() throws Exception {
        var state = BusinessTestWorld.create("livestock_food_production");
        var facility = state.industrialFacilities().getFirst();
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        var quote = ProductionWork.quote(state, facility, facility.allocatedWorkers());
        var stock = new HashMap<String, Double>();
        recipe.requiredInputsKg().forEach((id, kg) -> stock.put(id, kg * quote.batchesPerDay() * 2));
        state = state.toBuilder().industryAccounts(List.of(IndustryAccount.empty(facility.id())
                        .withInputStockKg(stock))).build();

        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        recipe.requiredInputsKg().keySet().forEach(id -> {
            var order = orders.get(id);
            if (order != null) orders.put(id, new MarketOrder(id, 0, order.demandKg(), order.pricePerKg(), 0));
        });
        state = state.withCommercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(),
                hub.transactionTariffRate(), hub.storageCapacityKg(), hub.currentStoredWeightKg(),
                hub.logisticsRangeUnits(), orders)));

        var constraints = ProductionConstraints.inspect(state, facility,
                new GridSupplyPricing.Forecast(Map.of(), Map.of()));

        assertFalse(constraints.stream().anyMatch(constraint -> constraint.kind().equals("Material")),
                "facility-held inputs must count even when the marketplace has no stock");
    }

    @Test void unavailableFertilizerIsNotReportedAsBlockingFarmProduction() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var facility = state.industrialFacilities().stream()
                .filter(candidate -> candidate.applicationId().equals("industrial_soil_cultivation"))
                .findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        recipe.farming().yieldInputWeights().keySet().forEach(id -> {
            var order = orders.get(id);
            orders.put(id, new MarketOrder(id, 0, order.demandKg(), order.pricePerKg(), 0));
        });
        state = state.withCommercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(),
                hub.transactionTariffRate(), hub.storageCapacityKg(), hub.currentStoredWeightKg(),
                hub.logisticsRangeUnits(), orders)));

        var constraints = ProductionConstraints.inspect(state, facility,
                new GridSupplyPricing.Forecast(Map.of(hub.entityId(), .02), Map.of()));

        assertFalse(constraints.stream().anyMatch(constraint -> constraint.kind().equals("Material")
                        && recipe.farming().yieldInputWeights().containsKey(constraint.resource())),
                "Optional nutrients affect farm yield, not whether cultivation can proceed");
    }
    @Test void supplyLeadTimesIncludeIndependentlyResearchedCorporateFactories() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays");
        var facility = facility("independent-smelter", "pyro_iron_smelting");
        String hubId = state.commercialHubs().getFirst().id();
        var original = state.corporations().getFirst();
        var independent = new Corporation(original.id(), original.name(), null, "site", original.marketOrientation(),
                original.liquidCapitalReserves(), List.of(facility.id()), original.ownedShipIds(),
                original.claimedVeinIds(), List.of());
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        for (var technology : DataModelLoader.loadTechnologies()) {
            knowledge = knowledge.learn(independent.id(), technology.id(), 1);
            for (String required : technology.requiredTechnologies()) knowledge = knowledge.learn(independent.id(), required, 1);
            for (var application : technology.applications()) {
                knowledge = knowledge.learn(independent.id(), application.id(), 1);
                for (String required : application.requiredTechnologies()) knowledge = knowledge.learn(independent.id(), required, 1);
            }
        }
        state = state.toBuilder().industrialFacilities(List.of(facility))
                .facilityMarketHubIds(Map.of(facility.id(), hubId)).corporations(List.of(independent))
                .developmentKnowledge(knowledge).industryAccounts(List.of(IndustryAccount.empty(facility.id()))).build();

        var leadTimes = SupplyLeadTimes.local(state, state.commercialHubs().getFirst());

        assertTrue(leadTimes.containsKey("pig_iron"));
    }
    @Test void independentCorporationPowerPlantUsesItsOwnResearchInConstraintReport() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays");
        String ownerId = "independent-power-company";
        var corporation = new Corporation(ownerId, "Independent power company", null, "site", "ENERGY",
                100_000, List.of("solar"), List.of(), List.of(), List.of());
        var plant = PowerPlantCatalog.find("solar_power");
        var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "solar", "site", "solar_power", ownerId, IndustrialFacility.PRIVATE_CORPORATE, 1,
                plant.requiredWorkers(), plant.workerProfessionId(), false, 0));
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                .learn(ownerId, "electricity", 1).learn(ownerId, "solar_power", 1);
        for (var technology : DataModelLoader.loadTechnologies()) for (var application : technology.applications()) {
            if (!"solar_power".equals(application.id())) continue;
            knowledge = knowledge.learn(ownerId, technology.id(), 1);
            for (String required : technology.requiredTechnologies()) knowledge = knowledge.learn(ownerId, required, 1);
            for (String required : application.requiredTechnologies()) knowledge = knowledge.learn(ownerId, required, 1);
        }
        state = state.toBuilder().industrialFacilities(List.of(facility)).corporations(List.of(corporation))
                .developmentKnowledge(knowledge).build();

        var constraints = ProductionConstraints.inspect(state, facility, new GridSupplyPricing.Forecast(Map.of(), Map.of()));

        assertFalse(constraints.stream().anyMatch(constraint -> constraint.kind().equals("Research")));
    }
    private IndustrialFacility facility(String id, String application) {
        var recipe = IndustryRecipeCatalog.find(application);
        return com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(id, "site", application, "producer-owner", IndustrialFacility.PRIVATE_CORPORATE, 1,
                recipe.work().equipment().referenceOperators(), recipe.work().equipment().operatorProfession(), false, 0));
    }
}
