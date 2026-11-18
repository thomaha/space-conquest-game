package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProgrammableMatterIndustryTest {
    @Test
    void fabricationAndAdvancedSensorUseAreDeclaredByApplications() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        TechnicalApplication fabrication = technologies.stream().flatMap(t -> t.applications().stream())
                .filter(app -> app.id().equals("programmable_matter_fabrication")).findFirst().orElseThrow();
        var recipe = fabrication.productionRecipe();
        assertEquals(java.util.Map.of("silicon", 400.0, "refined_gallium", 300.0, "gold", 300.0), recipe.inputsKg());
        assertEquals(java.util.Map.of("programmable_matter", 1000.0), recipe.outputsKg());
        assertTrue(fabrication.requiredTechnologies().containsAll(java.util.List.of(
                "industrial_production", "computers", "nanotechnology")));
        assertEquals(recipe, com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition(fabrication.id()).generation(1).recipe());

        TechnicalApplication scanners = technologies.stream().flatMap(t -> t.applications().stream())
                .filter(app -> app.id().equals("scanners")).findFirst().orElseThrow();
        assertEquals(3.5, scanners.productionRecipe().inputsKg().get("programmable_matter"));
    }

    @Test
    void fabricationConsumesItsInputsAndProducesItsProduct() throws Exception {
        var recipe = IndustryRecipeCatalog.find("programmable_matter_fabrication");
        var systems = DataModelLoader.loadSolarSystems();
        String body = systems.stream().flatMap(s -> s.planets().stream()).map(Planet::id).findFirst().orElseThrow();
        var knowledge = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .map(TechnicalApplication::id).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        knowledge.addAll(List.of("industrial_production", "computers", "nanotechnology"));
        var facility = installMachinery(new IndustrialFacility("pm-factory", body, recipe.applicationId(), "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, recipe.workersPerBatch(), "industrial_worker", false, 0), recipe);
        var orders = new HashMap<String, MarketOrder>();
        recipe.outputsKg().keySet().forEach(id -> orders.put(id,
                new MarketOrder(id, 0, 1e8, MarketProcessor.basePricePerKg(id), 0)));
        recipe.inputsKg().forEach((id, kg) -> orders.put(id,
                new MarketOrder(id, kg * 1000, 1e8, MarketProcessor.basePricePerKg(id), 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var state = GameState.builder().solarSystems(systems)
                .empires(List.of(new Empire("empire", "Empire", "human", "Individualist", 0, 0,
                        List.of(), List.of(), Map.of(), knowledge, List.of())))
                .corporations(List.of(new Corporation("corp", "Corp", "empire", body, "INDUSTRY", 1e12,
                        List.of("pm-factory"), List.of(), List.of())))
                .industrialFacilities(List.of(facility))
                .developmentKnowledge(DevelopmentKnowledge.empty().learn("empire", recipe.applicationId(), 1))
                .commercialHubs(List.of(new CommercialHub("hub", body, 0, 1e12, stored, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e12))).build();
        var result = new IndustryMarketProcessor().process(state,
                Map.of("pm-factory", recipe.workersPerBatch()), Map.of());
        var account = result.industryAccounts().getFirst();
        assertEquals(1000.0, account.producedKg().get("programmable_matter"), 1e-6);
        assertEquals(1000.0, account.soldKg().get("programmable_matter"), 1e-6);
        for (var input : recipe.inputsKg().entrySet())
            assertEquals(input.getValue() * 999, result.hubs().getFirst().activeOrders().get(input.getKey()).supplyKg(), 1e-6);
    }

    private IndustrialFacility installMachinery(IndustrialFacility facility, IndustryRecipeCatalog.Recipe recipe) throws Exception {
        var generation = DevelopmentKnowledge.definition(recipe.applicationId()).generation(1);
        var materials = DataModelLoader.loadMaterials();
        var installed = generation.equipment().stream().map(need -> {
            var material = materials.stream().filter(m -> m.equipment() != null
                    && m.equipment().type().equals(need.type()) && m.equipment().level() >= need.minimumLevel())
                    .findFirst().orElseThrow();
            return new FactoryInstallation.Machine(material.id(), need.type(), material.equipment().level(), need.quantityKg());
        }).toList();
        var equipment = recipe.work().equipment().withInstallation(new FactoryInstallation(generation.level(), 1, installed, List.of()));
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                facility.ownershipType(), facility.tier(), facility.allocatedWorkers(), facility.workerProfessionId(), false, 0, equipment);
    }
}
