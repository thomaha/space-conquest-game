package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GameClock;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.MaterialGradePolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalFactoryFacilityProcessorTest {
    @TempDir
    Path saveDirectory;

    @Test
    void everyMicrogravityFactoryApplicationHasAConstructibleOrbitalModuleDesign() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.development() != null)
                .filter(application -> application.development().generation(1) != null
                        && application.development().generation(1).recipe() != null
                        && application.development().generation(1).recipe().factory() != null
                        && "MICROGRAVITY_NATIVE".equals(application.development().generation(1)
                        .recipe().factory().environment())).toList();
        var materialIds = DataModelLoader.loadMaterials().stream().map(material -> material.id())
                .collect(java.util.stream.Collectors.toSet());

        assertFalse(applications.isEmpty());
        for (var application : applications) {
            var design = OrbitalFactoryModuleDesign.create(application.id());
            assertNotNull(design, application.id());
            assertEquals(application.id(), design.applicationId());
            assertEquals(application.development().generation(1).recipe(), design.generation().recipe());
            assertTrue(materialIds.containsAll(design.constructionMaterialsKg().keySet()), application.id());
            double shellBillKg = design.template().constructionMaterialsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            double componentAndEquipmentKg = design.constructionMaterialsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum() - shellBillKg;
            assertEquals(design.template().module().dryMassKg() + componentAndEquipmentKg,
                    design.dryMassKg(), 1e-6, application.id());
        }
    }

    @Test
    void linkedStationModuleProjectsIntoSharedIndustryAtTheStationSite() {
        var module = new StationModule("factory-module", "Orbital processor", "ORBITAL_FACTORY",
                4, 5000, 20, 0, 0, Map.of(), "industrial_worker", 40,
                true, 0, 0, 0, 0, 0, 0, 0, null, null, null,
                null, 0, "copper_flotation");
        var station = new OrbitalStation("station", "Orbital base", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(module), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var unrelated = new com.spaceconquest.engine.industry.IndustrialFacility("surface", "earth",
                "copper_flotation", "empire", com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE,
                1, 1000, "industrial_worker", false, 0);
        var state = GameState.builder().orbitalStations(List.of(station))
                .industrialFacilities(List.of(unrelated)).build();

        var updated = new OrbitalFactoryFacilityProcessor().synchronize(state);

        assertEquals(2, updated.industrialFacilities().size());
        var orbital = updated.industrialFacilities().stream()
                .filter(facility -> facility.planetId().equals(station.id())).findFirst().orElseThrow();
        assertEquals(OrbitalFactoryFacilityProcessor.facilityId(module.id()), orbital.id());
        assertEquals("copper_flotation", orbital.applicationId());
        assertEquals(40, orbital.allocatedWorkers());
        assertEquals("earth", updated.industrialFacilities().getFirst().planetId());
        assertSame(updated, new OrbitalFactoryFacilityProcessor().synchronize(updated));
    }

    @Test
    void populationInitiatedWorkCannotBeProjectedFromAnOrbitalFactoryModule() {
        var application = "artisanal_gold_mining";
        assertTrue(com.spaceconquest.engine.industry.ProductionWork.definition(application).populationInitiated());
        var module = new StationModule("artisan-module", "Artisan mining", "ORBITAL_FACTORY",
                1, 1000, 0, 0, 0, Map.of(), "miner", 1, true,
                0, 0, 0, 0, 0, 0, 0, null, null, null, null, 0, application);
        var station = new OrbitalStation("station", "Orbital base", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(module), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);

        var failure = assertThrows(IllegalStateException.class,
                () -> new OrbitalFactoryFacilityProcessor().synchronize(
                        GameState.builder().orbitalStations(List.of(station)).build()));
        assertTrue(failure.getMessage().contains("cannot be commissioned as industrial production"));
    }

    @Test
    void unpoweredFactoryModuleHasNoProductionCrew() {
        var module = new StationModule("factory-module", "Orbital processor", "ORBITAL_FACTORY",
                4, 5000, 20, 0, 0, Map.of(), "industrial_worker", 40,
                false, 0, 0, 0, 0, 0, 0, 0, null, null, null,
                null, 0, "copper_flotation");
        var station = new OrbitalStation("station", "Orbital base", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(module), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var previouslyStaffed = new com.spaceconquest.engine.industry.IndustrialFacility(
                OrbitalFactoryFacilityProcessor.facilityId(module.id()), station.id(), "copper_flotation",
                "empire", com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE,
                1, 40, "industrial_worker", false, 0);

        var updated = new OrbitalFactoryFacilityProcessor().synchronize(
                GameState.builder().orbitalStations(List.of(station))
                        .industrialFacilities(List.of(previouslyStaffed)).build());

        assertEquals(0, updated.industrialFacilities().getFirst().allocatedWorkers());
    }

    @Test
    void commissionedOrbitalFactoryUsesItsDeliveredConstructionStockAndEquipment() throws Exception {
        var design = OrbitalFactoryModuleDesign.create("orbital_copper_smelting");
        var module = design.module("copper-smelter").withInstalledMaterialSources(design.constructionMaterialsKg())
                .withConstructionApplicationIds(List.of("orbital_factory_construction_test"));
        var station = new OrbitalStation("station", "Orbital base", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(module), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = GameState.builder().solarSystems(List.of()).orbitalStations(List.of(station)).build();

        var updated = new OrbitalFactoryFacilityProcessor().synchronize(state);
        var facility = updated.industrialFacilities().getFirst();
        var installation = facility.productionEquipment().installation();

        assertEquals(design.generation().size(1).materialsKg(), installation.embodiedMaterialsKg());
        assertEquals(15_000_000, installation.machinery().stream().mapToDouble(machine -> machine.kg()).sum());
        double expectedFactoryStockKg = design.generation().size(1).materialsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum() + design.generation().size(1).equipment().stream()
                .mapToDouble(need -> need.quantityKg()).sum();
        assertEquals(expectedFactoryStockKg,
                installation.installedMaterialSourcesKg().values().stream().mapToDouble(Double::doubleValue).sum());
        assertTrue(installation.constructionMaterialReceipts().stream()
                .anyMatch(receipt -> receipt.sourceMaterialId().equals("steel")));
        assertSame(updated, new OrbitalFactoryFacilityProcessor().synchronize(updated));

        var saves = new SaveGameManager(saveDirectory);
        var file = saves.save("orbital-factory-receipts", updated, 1, GameClock.START_TIME.toString());
        var reloaded = saves.load(file.toFile()).toGameState(updated.turn(), updated.status());
        var reloadedModule = reloaded.orbitalStations().getFirst().modules().getFirst();
        assertEquals(module.installedMaterialSourcesKg(), reloadedModule.installedMaterialSourcesKg());
        assertEquals(module.constructionApplicationIds(), reloadedModule.constructionApplicationIds());
        assertEquals(installation.installedMaterialSourcesKg(), reloaded.industrialFacilities().getFirst()
                .productionEquipment().installation().installedMaterialSourcesKg());
    }

    @Test
    void orbitalModuleRetainsSelectedFactoryGenerationAndSize() throws Exception {
        var design = OrbitalFactoryModuleDesign.create("antimatter_production_app", 2, 2);
        assertNotNull(design);
        var module = design.module("graded-factory");
        assertEquals((int) Math.ceil(design.generation().recipe().workersPerBatch()
                        * (1 - design.generation().recipe().work().equipment().autonomousFraction())
                        * com.spaceconquest.engine.industry.FactorySizing.multiplier(2)),
                module.requiredWorkers());
        var station = new OrbitalStation("station", "Orbital base", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 80, List.of(module), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);

        var updated = new OrbitalFactoryFacilityProcessor().synchronize(
                GameState.builder().orbitalStations(List.of(station)).build());
        var facility = updated.industrialFacilities().getFirst();
        var installation = facility.productionEquipment().installation();

        assertEquals(2, module.productionSophistication());
        assertEquals(2, module.productionSize());
        assertEquals(2, installation.sophistication());
        assertEquals(2, installation.size());
        assertEquals(design.generation().size(2).materialsKg(), installation.embodiedMaterialsKg());
        assertEquals(design.template().constructionMaterialsKg().values().stream()
                        .mapToDouble(Double::doubleValue).sum()
                        * com.spaceconquest.engine.industry.FactorySizing.multiplier(2),
                design.shellConstructionMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);

        var saves = new SaveGameManager(saveDirectory);
        var file = saves.save("orbital-factory-grade-and-size", updated, 1, GameClock.START_TIME.toString());
        var reloaded = saves.load(file.toFile()).toGameState(updated.turn(), updated.status());
        var savedModule = reloaded.orbitalStations().getFirst().modules().getFirst();
        assertEquals(2, savedModule.productionSophistication());
        assertEquals(2, savedModule.productionSize());
        assertEquals(updated.industrialFacilities().getFirst().productionEquipment().installation(),
                reloaded.industrialFacilities().getFirst().productionEquipment().installation());
    }

    @Test
    void orbitalModuleBuildRecordsHigherGradeMarketStockAsTheInstalledSource() throws Exception {
        var design = OrbitalFactoryModuleDesign.create("orbital_copper_smelting");
        var toolRequirement = design.constructionMaterialsKg().keySet().stream()
                .filter(id -> id.equals("metalworking_tools_l0")).findFirst().orElseThrow();
        var upgradedSource = "metalworking_tools_l1";
        var bill = design.constructionMaterialsKg();
        var orders = new java.util.HashMap<String, MarketOrder>();
        bill.forEach((materialId, kg) -> {
            if (!materialId.equals(toolRequirement)) orders.put(materialId,
                    new MarketOrder(materialId, kg, 0, 0, 0));
        });
        orders.put(upgradedSource, new MarketOrder(upgradedSource, bill.get(toolRequirement), 0, 0, 0));

        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 0, 0, Map.of(), "technician", 0, true);
        var station = new OrbitalStation("station", "Orbital base", "sol", "planet", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(control), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow",
                List.of(new Planet("planet", "Planet", "", 1, 1, 1, 0, 1,
                        "terrestrial", "", false, 0, List.of(), List.of(), List.of())), List.of());
        var hub = new CommercialHub("hub", station.id(), 0, 100_000_000, 100_000_000,
                10, orders);
        var project = new ConstructionDeploymentProject("factory-project", "", "sol", "planet",
                ConstructionDeploymentProject.TYPE_STATION_MODULE, 0, 2, "empire", bill, Map.of(),
                design.template().module().name(), station.ownershipType(), station.id(),
                design.module("factory-module"), 0, "steel", 0, 0, false);
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(new Empire("empire",
                        "Empire", "human", "Individualist", 1_000_000_000, 0, List.of("sol"),
                        List.of(), Map.of(), List.of(), List.of())))
                .orbitalStations(List.of(station)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 1_000_000_000)))
                .constructionProjects(List.of(project)).build();

        var processor = new MacroStructureProcessor();
        var partial = processor.advanceConstructionProjects(state);
        var partialProject = partial.constructionProjects().getFirst();
        assertTrue(partialProject.consumedMaterialSourcesKg().containsKey(upgradedSource));
        assertFalse(partialProject.consumedMaterialSourcesKg().containsKey(toolRequirement));

        var saves = new SaveGameManager(saveDirectory);
        var saved = saves.save("partial-orbital-factory-build", partial, 1, GameClock.START_TIME.toString());
        var reloaded = saves.load(saved.toFile()).toGameState(partial.turn(), partial.status());
        var resumed = processor.advanceConstructionProjects(reloaded);
        assertTrue(resumed.constructionProjects().isEmpty());

        var completed = resumed;
        var installed = completed.orbitalStations().getFirst().modules().stream()
                .filter(module -> module.id().equals("factory-module")).findFirst().orElseThrow();
        assertTrue(MaterialGradePolicy.qualifyingMaterialIds(toolRequirement, MaterialGradePolicy.catalog())
                .contains(upgradedSource));
        assertEquals(bill.get(toolRequirement), installed.installedMaterialSourcesKg().get(upgradedSource));
        assertFalse(installed.installedMaterialSourcesKg().containsKey(toolRequirement));

        var commissioned = new OrbitalFactoryFacilityProcessor().synchronize(completed);
        var installation = commissioned.industrialFacilities().getFirst().productionEquipment().installation();
        assertEquals(bill.get(toolRequirement), installation.installedMaterialSourcesKg().get(upgradedSource));
        assertFalse(installation.installedMaterialSourcesKg().containsKey(toolRequirement));

        var wreck = SpaceDebrisField.fromDestroyedStation(completed.orbitalStations().getFirst(),
                "sol", "ORBIT", "planet");
        assertEquals(bill.get(toolRequirement), wreck.recoverableMaterialsKg().get(upgradedSource));
        assertFalse(wreck.recoverableMaterialsKg().containsKey(toolRequirement));
        assertTrue(wreck.foreignApplicationIds().contains("orbital_copper_smelting"));
    }
}
