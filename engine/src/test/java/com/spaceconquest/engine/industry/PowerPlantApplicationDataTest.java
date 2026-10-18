package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.spaceconquest.engine.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PowerPlantApplicationDataTest {
    @Test void applicationValuesDriveActualOutputStaffingAndPaidFuelWithoutCodeChanges() throws Exception {
        var mapper = new ObjectMapper();
        var app = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.powerPlant() != null).findFirst().orElseThrow();
        ObjectNode data = mapper.valueToTree(app); var plantData = (ObjectNode) data.get("powerPlant");
        data.remove("development"); data.put("id", "experimental_generator");
        plantData.put("kwPerTier", 8000); plantData.put("requiredWorkers", 200); plantData.put("fuelKgPerTierDay", 40);
        plantData.put("fuelMaterialId", "hydrocarbons"); plantData.put("requiredTechnology", "electricity"); plantData.put("environment", "ANY");
        var tuned = mapper.treeToValue(data, TechnicalApplication.class).powerPlant();
        var known = new ArrayList<>(app.requiredTechnologies()); known.add("electricity"); known.add(app.id());
        var empire = new Empire("owner", "Owner", "human", "Individualist", 1000, 0, List.of(), List.of(), Map.of(), known, List.of());
        var facility = new IndustrialFacility("plant", "world", "experimental_generator", "owner", IndustrialFacility.PUBLIC_STATE, 1, 200, "technician", false, 0);
        var hub = new CommercialHub("hub", "world", 0, 1000, 500, 10, Map.of("hydrocarbons", new MarketOrder("hydrocarbons", 500, 0, 2, 0)));
        var state = GameState.builder().empires(List.of(empire)).industrialFacilities(List.of(facility)).commercialHubs(List.of(hub))
                .industryAccounts(List.of(IndustryAccount.empty("plant").withOperatingCash(1000))).build();
        var generator = new PowerGenerationProcessor(Map.of("experimental_generator", tuned));
        var full = generator.process(state, Map.of("plant", 200), Map.of("plant", 100.0), false);
        assertEquals(8000, full.generationKw().get("world")); assertEquals(80, full.accounts().getFirst().inputCostsCredits());
        assertEquals(460, full.hubs().getFirst().activeOrders().get("hydrocarbons").supplyKg());
        var half = generator.process(state, Map.of("plant", 100), Map.of("plant", 50.0), false);
        assertEquals(4000, half.generationKw().get("world")); assertEquals(40, half.accounts().getFirst().inputCostsCredits());
        assertEquals(100, half.accounts().getFirst().paidWorkers());
    }
    @Test void everyPlantIsDefinedByAnApplicationWithValidConstructionInputsAndProfession() throws Exception {
        var materials = DataModelLoader.loadMaterials().stream().map(Material::id).toList();
        var professions = DataModelLoader.loadProfessions().stream().map(Profession::id).toList();
        var apps = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream()).toList();
        assertEquals(8, PowerPlantCatalog.all().size());
        for (var entry : PowerPlantCatalog.all().entrySet()) {
            var app = apps.stream().filter(a -> entry.getKey().equals(a.id())).findFirst().orElseThrow();
            assertEquals(entry.getValue(), app.powerPlant());
            assertEquals(entry.getValue(), app.development().generation(1).powerPlant());
            assertEquals(10, app.development().generation(1).sizes().size());
            assertTrue(materials.containsAll(entry.getValue().constructionMaterialsKg().keySet()));
            assertTrue(professions.contains(entry.getValue().workerProfessionId()));
        }
    }
}
