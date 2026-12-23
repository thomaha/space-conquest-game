package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketBodyMaterialPathTest {
    @TempDir
    Path saveDirectory;

    private static DevelopmentKnowledge blueprintKnowledge() {
        var knowledge = DevelopmentKnowledge.empty();
        var applications = new java.util.ArrayList<String>(List.of("spacecraft", "ship_structure_forming",
                "reusable_silica_tps_tile_forming", "nomex_sip_felt_fabrication",
                "rtv_silicone_adhesive_fabrication"));
        applications.addAll(ChemicalFreighterCatalog.modules("mod_hydrolox_rocket").stream()
                .map(ShipApplicationProduction::applicationId).filter(java.util.Objects::nonNull).toList());
        for (String applicationId : applications) {
            var definition = DevelopmentKnowledge.definition(applicationId);
            var generation = definition == null ? null : definition.generation(1);
            if (generation != null) for (var requirement : generation.productRequirements().entrySet())
                knowledge = knowledge.learn("owner", requirement.getKey(), requirement.getValue());
        }
        return knowledge;
    }

    @Test void frameMassUsesSelectedStockDensityForApplicationDefinedVolume() {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100, 0,
                java.util.List.of("sol"), java.util.List.of(), java.util.Map.of(), java.util.List.of(), java.util.List.of());
        var state = GameState.builder().empires(java.util.List.of(owner))
                .developmentKnowledge(blueprintKnowledge()).build();
        var aluminum = HullTechnology.frame(state, "owner", "formed_ship_structure", 30);
        var aluminumLithium = HullTechnology.frame(state, "owner", "formed_aluminum_lithium_2195_structure", 30);
        var aluminumLithiumGradeTen = HullTechnology.frame(state, "owner",
                "formed_aluminum_lithium_2195_structure_l10", 30);
        var steel = HullTechnology.frame(state, "owner", "steel_armor_plate", 30);
        assertNotNull(aluminum);
        assertNotNull(aluminumLithium);
        assertNotNull(aluminumLithiumGradeTen);
        assertNotNull(steel);
        assertEquals(15000, aluminum.frameMassKg(), 0.01);
        assertEquals(aluminum.frameMassKg() * 2.71 / 2.84, aluminumLithium.frameMassKg(), 0.01);
        assertEquals(aluminumLithium.frameMassKg(), aluminumLithiumGradeTen.frameMassKg(), 0.01);
        assertEquals(aluminum.frameMassKg() * 7.85 / 2.84, steel.frameMassKg(), 0.01);
    }

    @Test void frameOffersApplicationProducedFormedAluminumAndSteelStocks() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        var applications = technologies.stream().flatMap(technology -> technology.applications().stream()).toList();
        var spacecraft = applications.stream().filter(application -> "spacecraft".equals(application.id()))
                .findFirst().orElseThrow();
        assertEquals("formed_ship_structure", HullTechnology.baselineStructuralMaterialId());
        var expectedStocks = new java.util.ArrayList<>(java.util.List.of("formed_ship_structure",
                "formed_carbon_fiber_structure", "formed_carbon_fiber_cnt_structure",
                "formed_aluminum_lithium_2195_structure"));
        for (int grade = 2; grade <= 10; grade++)
            expectedStocks.add("formed_aluminum_lithium_2195_structure_l" + grade);
        expectedStocks.add("steel_armor_plate");
        for (int grade = 2; grade <= 10; grade++)
            expectedStocks.add("formed_carbon_fiber_structure_l" + grade);
        for (int grade = 2; grade <= 10; grade++)
            expectedStocks.add("formed_carbon_fiber_cnt_structure_l" + grade);
        assertEquals(expectedStocks, HullTechnology.baselineStructuralMaterialIds());
        var assembly = spacecraft.hullTechnology().assemblyTechnology();
        assertEquals(java.util.Map.of("@hull", 1.0), assembly.frameMaterialsPerKg());
        assertEquals(java.util.Map.of("steel_armor_plate", 1000.0), assembly
                .recipe(assembly.frameMaterialsPerKg(), 1000, "steel_armor_plate", 10).materialsKg());

        var alloying = applications.stream().filter(application -> "aluminum_copper_ship_alloying".equals(application.id()))
                .findFirst().orElseThrow(() -> new AssertionError("New technology applications loaded: "
                        + applications.stream().map(application -> application.id()).filter(id -> id.contains("ship_")).toList()));
        assertEquals(java.util.Map.of("aluminum_copper_ship_alloy", 1000.0), alloying.productionRecipe().outputsKg());
        var forming = applications.stream().filter(application -> "ship_structure_forming".equals(application.id()))
                .findFirst().orElseThrow();
        assertEquals(750.0, forming.productionRecipe().inputsKg().get("aluminum_copper_ship_alloy"));
        assertEquals(300.0, forming.productionRecipe().inputsKg().get("aluminum_magnesium_alloy"));
        assertEquals(java.util.Map.of("formed_ship_structure", 1000.0, "aluminum_structural_scrap", 50.0),
                forming.productionRecipe().outputsKg());
        var steelForming = applications.stream().filter(application -> "steel_armor_plate_forming".equals(application.id()))
                .findFirst().orElseThrow();
        assertEquals(1000.0, steelForming.productionRecipe().outputsKg().get("steel_armor_plate"));

        var materials = DataModelLoader.loadMaterials();
        var alloy = materials.stream().filter(material -> "aluminum_copper_ship_alloy".equals(material.id()))
                .findFirst().orElseThrow();
        var structure = materials.stream().filter(material -> "formed_ship_structure".equals(material.id()))
                .findFirst().orElseThrow();
        var scrap = materials.stream().filter(material -> "aluminum_structural_scrap".equals(material.id()))
                .findFirst().orElseThrow();
        assertNotNull(alloy.composition());
        assertEquals(structure.composition(), scrap.composition());
        assertTrue(structure.composition().getOrDefault("Mg", 0.0) > 0);
        assertEquals(100.0, structure.composition().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
    }

    @Test void blueprintConstructionQuoteConsumesTheSelectedAluminumLithiumFrameStockAtAnyGrade() throws Exception {
        var applicationIds = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .map(com.spaceconquest.engine.TechnicalApplication::id).collect(java.util.stream.Collectors.toSet());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(),
                java.util.Map.of(), List.of("rocketry", "hydrolox_propulsion", "nuclear_fission", "electricity",
                "solar_power", "industrial_production", "electronics", "electronic_computers"), List.of());
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .developmentKnowledge(blueprintKnowledge()).build();
        for (int grade : List.of(1, 10)) {
            var selectedStock = grade == 1 ? "formed_aluminum_lithium_2195_structure"
                    : "formed_aluminum_lithium_2195_structure_l" + grade;
            var specification = new ShipDesignSpecification("al-li-quote-l" + grade, "Al-Li freighter", "owner",
                    ShipRole.CARGO_TRANSPORT, selectedStock,
                    ChemicalFreighterCatalog.modules("mod_hydrolox_rocket"), com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 0.5);
            var evaluation = ShipBlueprintFactory.evaluate(state, specification);
            assertTrue(evaluation.valid(), evaluation.errors().toString());

            var frameMassKg = evaluation.design().hullFrame().frameMassKg();
            var quote = ShipConstructionRequirements.estimate(evaluation.design());
            assertEquals(frameMassKg, evaluation.design().assembly().frame().materialsKg().get(selectedStock), 0.01);
            assertEquals(evaluation.design().assembly().total().materialsKg(), quote.materialsKg());
            assertTrue(quote.materialsKg().get(selectedStock) >= frameMassKg);
            var wreck = SpaceDebrisField.fromDestroyedShip(new ShipInstance("destroyed-" + grade,
                            evaluation.design().id(), "owner", ShipConstructionProcessor.COMMISSIONED_HULL_HEALTH,
                            0, 0, Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS), evaluation.design(),
                    "sol", "ORBIT", "earth");
            assertTrue(wreck.foreignApplicationIds().contains(evaluation.design().hullFrame().applicationId()));
            assertTrue(applicationIds.containsAll(wreck.foreignApplicationIds()), wreck.foreignApplicationIds().toString());
            if (grade == 1) assertHigherGradeSubstitutionReceipt(evaluation.design(), quote.materialsKg(), frameMassKg);
        }
    }

    @Test void shipBlueprintArmorReceiptUsesSelectedFinishedPlatingAndHullArea() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(),
                Map.of(), List.of("rocketry", "hydrolox_propulsion", "nuclear_fission", "electricity",
                "solar_power", "industrial_production", "electronics", "electronic_computers"), List.of());
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .developmentKnowledge(blueprintKnowledge()).build();
        var modules = ChemicalFreighterCatalog.modules("mod_hydrolox_rocket");
        var steel = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("steel-armor",
                "Steel armored freighter", "owner", ShipRole.CARGO_TRANSPORT, "formed_ship_structure",
                modules, com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 5));
        assertTrue(steel.valid(), steel.errors().toString());
        var steelArmor = steel.design().assembly().armor();
        assertEquals(steel.design().hullGeometry().externalSurfaceAreaM2()
                        * com.spaceconquest.engine.ArmorRating.massKgPerSquareMeter(
                                com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 5),
                steelArmor.materialsKg().get(com.spaceconquest.engine.ArmorRating.defaultMaterialId()), 1e-6);
        assertEquals(steelArmor.materialsKg().get(com.spaceconquest.engine.ArmorRating.defaultMaterialId()),
                ShipConstructionRequirements.estimate(steel.design()).materialsKg()
                        .get(com.spaceconquest.engine.ArmorRating.defaultMaterialId()));
        var thicker = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("thicker-armor",
                "Thicker armored freighter", "owner", ShipRole.CARGO_TRANSPORT, "formed_ship_structure",
                modules, com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 10));
        assertTrue(thicker.valid(), thicker.errors().toString());
        assertEquals(2 * steelArmor.materialsKg().get(com.spaceconquest.engine.ArmorRating.defaultMaterialId()),
                thicker.design().assembly().armor().materialsKg()
                        .get(com.spaceconquest.engine.ArmorRating.defaultMaterialId()), 1e-6);
        assertEquals(2 * steelArmor.workHours(), thicker.design().assembly().armor().workHours(), 1e-6);

        var geometry = steel.design().hullGeometry();
        var largerGeometry = new ShipHullGeometry(geometry.cylindricalLengthM() * 2,
                geometry.diameterM() * 2, geometry.noseLengthM() * 2);
        var larger = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("larger-hull",
                "Larger armored freighter", "owner", ShipRole.CARGO_TRANSPORT, "formed_ship_structure",
                modules, com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 5, null, List.of(), ShipMissionProfile.GENERAL_PURPOSE,
                null, largerGeometry));
        assertTrue(larger.valid(), larger.errors().toString());
        assertTrue(larger.design().assembly().armor().materialsKg().get("steel_armor_plate")
                > steelArmor.materialsKg().get("steel_armor_plate"));
        assertTrue(larger.design().totalDryMassKg() > steel.design().totalDryMassKg());

        var steelAssembly = steel.design().assembly();
        double requiredTi64Plate = steelAssembly.armor().materialsKg()
                .get(com.spaceconquest.engine.ArmorRating.defaultMaterialId());
        var ti64Armor = new ShipProductionReceipt(Map.of("titanium_6al4v_armor_plate", requiredTi64Plate),
                steelAssembly.armor().workHours());
        var ti64Assembly = new ShipBlueprintAssembly(steelAssembly.frame(), ti64Armor, steelAssembly.returnProtection(),
                steelAssembly.integration(), steelAssembly.installations(), steelAssembly.returnProtectionAreaM2());
        var ti64Design = new ShipDesign(steel.design().id(), steel.design().name(), steel.design().ownerEntityId(),
                steel.design().role(), steel.design().hullMaterialId(), steel.design().equippedModuleIds(),
                "titanium_6al4v_armor_plate", steel.design().armorThicknessCm(), steel.design().totalDryMassKg(),
                steel.design().maxCargoMassKg(), steel.design().fuelCapacityKg(), steel.design().powerBalanceKw(),
                steel.design().calculatedStructuralIntegrity(), steel.design().minLaunchThrustRequiredN(),
                steel.design().totalThrustN(), steel.design().isValidForLaunch(), steel.design().isProprietaryCorporateDesign(),
                steel.design().manufacturingProfile(), steel.design().powerProfile(), steel.design().sensorProfile(),
                steel.design().combatModules(), steel.design().hullFrame(), ti64Assembly, steel.design().missionProfile(),
                steel.design().returnProtectionMaterialId(), steel.design().hullGeometry());
        var receipt = ShipyardMaterialReceipt.capture(ti64Design,
                Map.of("titanium_6al4v_armor_plate_l10", requiredTi64Plate));
        assertEquals(requiredTi64Plate, receipt.armorMaterialsKg().get("titanium_6al4v_armor_plate_l10"), 1e-6);
        assertFalse(receipt.armorMaterialsKg().containsKey("titanium_6al4v_armor_plate"));
    }

    @Test void wholeVehicleReturnProtectionIsSeparateMassAndShipyardMaterialBill() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "reusable_silica_tps_tile_forming".equals(candidate.id())).findFirst().orElseThrow();
        var parent = DataModelLoader.loadTechnologies().stream()
                .filter(technology -> technology.applications().contains(application)).findFirst().orElseThrow();
        var unlocked = new java.util.ArrayList<>(List.of("rocketry", "hydrolox_propulsion", "nuclear_fission",
                "electricity", "solar_power", "industrial_production", "electronics", "electronic_computers",
                application.id(), parent.id(), "thermal_protection_attachment_materials",
                "nomex_sip_felt_fabrication", "rtv_silicone_adhesive_fabrication"));
        unlocked.addAll(application.requiredTechnologies());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(),
                Map.of(), unlocked, List.of());
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .developmentKnowledge(blueprintKnowledge()).build();
        var oneWay = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("one-way", "One-way", "owner",
                ShipRole.CARGO_TRANSPORT, "formed_ship_structure", ChemicalFreighterCatalog.modules("mod_hydrolox_rocket"),
                com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 0.5));
        assertTrue(oneWay.valid(), oneWay.errors().toString());
        assertTrue(oneWay.design().assembly().returnProtection().materialsKg().isEmpty());
        for (String stock : List.of("frci_silica_tps_tile_stock", "frci_silica_tps_tile_stock_l10")) {
            var specification = new ShipDesignSpecification("return-" + stock, "Returning freighter", "owner",
                    ShipRole.CARGO_TRANSPORT, "formed_ship_structure", ChemicalFreighterCatalog.modules("mod_hydrolox_rocket"),
                    com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 0.5, oneWay.design().hullFrame().totalSlots(), List.of(), ShipMissionProfile.GENERAL_PURPOSE, stock);
            var returning = ShipBlueprintFactory.evaluate(state, specification);
            assertTrue(returning.valid(), returning.errors().toString());
            double wear = HullTechnology.assemblyTechnology(returning.design().hullFrame())
                    .returnProtectionWearFractionPerEntry();
            assertEquals(0.02, wear, 1e-9);
            var worn = ShipModuleDamage.empty().atmosphericReentryWear(returning.design());
            assertEquals(2.0, worn.returnProtectionDamage(), 1e-9);
            int engineMount = returning.design().equippedModuleIds().indexOf("mod_hydrolox_rocket");
            assertTrue(engineMount >= 0);
            var engineWorn = ShipModuleDamage.empty().poweredHourWear(returning.design(), 24);
            assertEquals(ShipModuleDamage.DURABILITY * 0.00001 * 24,
                    engineWorn.damageByMount().get(engineMount), 1e-9);
            assertSame(engineWorn, engineWorn.poweredHourWear(returning.design(), 0));
            var materialsPerPoint = ShipModuleDamage.returnProtectionMaterialsPerPoint(returning.design());
            returning.design().assembly().returnProtection().materialsKg().forEach((material, kg) ->
                    assertEquals(kg / ShipModuleDamage.DURABILITY, materialsPerPoint.get(material), 1e-9));
            var remainingModuleWear = new java.util.HashMap<>(worn.damageByMount());
            remainingModuleWear.remove(ShipModuleDamage.RETURN_PROTECTION_MOUNT);
            assertEquals(new ShipModuleDamage(remainingModuleWear),
                    worn.repair(ShipModuleDamage.RETURN_PROTECTION_MOUNT, 2));
            double protectionKg = returning.design().assembly().returnProtection().materialsKg().get(stock);
            var geometry = HullTechnology.assemblyTechnology(returning.design().hullFrame());
            double expectedArea = returning.design().hullGeometry().externalSurfaceAreaM2();
            assertEquals(expectedArea * geometry.returnProtectionKgPerSquareMeter(), protectionKg, 0.01);
            assertEquals(expectedArea * 0.3516,
                    returning.design().assembly().returnProtection().materialsKg().get("nomex_sip_felt"), 0.01);
            assertEquals(expectedArea * 0.568,
                    returning.design().assembly().returnProtection().materialsKg().get("rtv_silicone_adhesive"), 0.01);
            assertEquals(expectedArea, returning.design().assembly().returnProtectionAreaM2(), 0.01);
            var constructionMaterials = ShipConstructionRequirements.estimate(returning.design()).materialsKg();
            var yardReceipt = ShipyardMaterialReceipt.capture(returning.design(), constructionMaterials);
            assertEquals(protectionKg, yardReceipt.returnProtectionMaterialsKg().get(stock), 0.01);
            assertEquals(expectedArea * 0.3516, yardReceipt.returnProtectionMaterialsKg().get("nomex_sip_felt"), 0.01);
            assertEquals(expectedArea * 0.568,
                    yardReceipt.returnProtectionMaterialsKg().get("rtv_silicone_adhesive"), 0.01);
            var refit = ShipModelComparison.compare(oneWay.design(), returning.design());
            assertTrue(refit.returnProtectionChange());
            assertEquals(protectionKg, refit.returnProtection().materialsKg().get(stock), 0.01);
            assertEquals(expectedArea * 0.3516, refit.returnProtection().materialsKg().get("nomex_sip_felt"), 0.01);
            assertTrue(returning.design().totalDryMassKg() > oneWay.design().totalDryMassKg());
            var longerGeometry = new ShipHullGeometry(returning.design().hullGeometry().cylindricalLengthM() * 2,
                    returning.design().hullGeometry().diameterM());
            var longerSpec = new ShipDesignSpecification("longer-" + stock, "Longer freighter", "owner",
                    ShipRole.CARGO_TRANSPORT, "formed_ship_structure", ChemicalFreighterCatalog.modules("mod_hydrolox_rocket"),
                    com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 0.5, oneWay.design().hullFrame().totalSlots(), List.of(),
                    ShipMissionProfile.GENERAL_PURPOSE, stock, longerGeometry);
            var longer = ShipBlueprintFactory.evaluate(state, longerSpec);
            assertTrue(longer.valid(), longer.errors().toString());
            assertTrue(longer.design().assembly().returnProtectionAreaM2() > expectedArea);
            assertTrue(longer.design().assembly().returnProtection().materialsKg().get(stock) > protectionKg);
            assertTrue(longer.design().assembly().returnProtection().materialsKg().get("nomex_sip_felt")
                    > returning.design().assembly().returnProtection().materialsKg().get("nomex_sip_felt"));
            var undersized = new ShipDesignSpecification("undersized-" + stock, "Undersized freighter", "owner",
                    ShipRole.CARGO_TRANSPORT, "formed_ship_structure", ChemicalFreighterCatalog.modules("mod_hydrolox_rocket"),
                    com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 0.5, oneWay.design().hullFrame().totalSlots(), List.of(),
                    ShipMissionProfile.GENERAL_PURPOSE, stock, new ShipHullGeometry(1, 1));
            var rejected = ShipBlueprintFactory.evaluate(state, undersized);
            assertTrue(!rejected.valid());
            assertTrue(rejected.errors().stream().anyMatch(error -> error.contains("minimum interior volume")));
        }
    }

    @Test void refitReplacesOnlyChangedMaterialReceiptsAndKeepsRetainedComponentGrades() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(),
                Map.of(), List.of("rocketry", "hydrolox_propulsion", "nuclear_fission", "electricity",
                "solar_power", "industrial_production", "electronics", "electronic_computers"), List.of());
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .developmentKnowledge(blueprintKnowledge()).build();
        var modules = ChemicalFreighterCatalog.modules("mod_hydrolox_rocket");
        var source = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("source", "Al-Li freighter", "owner",
                ShipRole.CARGO_TRANSPORT, "formed_aluminum_lithium_2195_structure_l10", modules,
                com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 0.5)).design();
        var target = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("target", "Aluminum freighter", "owner",
                ShipRole.CARGO_TRANSPORT, "formed_ship_structure", modules,
                com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 0.5)).design();
        var sourceBill = ShipConstructionRequirements.estimate(source).materialsKg();
        var previous = ShipyardMaterialReceipt.capture(source, sourceBill);
        var changes = ShipModelComparison.compare(source, target);
        var delivered = new java.util.HashMap<>(changes.total().materialsKg());
        double targetFrameMass = delivered.remove("formed_ship_structure");
        delivered.put("formed_ship_structure_l10", targetFrameMass);

        var refitted = ShipyardMaterialReceipt.afterRefit(previous, source, target, changes, delivered);

        assertEquals(targetFrameMass, refitted.frameMaterialsKg().get("formed_ship_structure_l10"), 0.01);
        assertTrue(refitted.frameMaterialsKg().keySet().stream()
                .noneMatch(id -> id.startsWith("formed_aluminum_lithium_2195_structure")));
        for (var retained : changes.retainedIdentities().entrySet())
            assertEquals(previous.componentMaterialsKg().get(retained.getValue()),
                    refitted.componentMaterialsKg().get(retained.getKey()));

        var ship = new ShipInstance("refitted-ship", source.id(), "owner", 1_000, 0, 0, Map.of());
        var fleet = new Fleet("refit-fleet", "Refit fleet", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship));
        var plan = new ShipRefitPlan(ship.id(), source.id(), changes.retainedIdentities());
        var refittedFleet = plan.complete(GameState.builder().shipDesigns(List.of(source, target)).build(), fleet, target);
        assertEquals(target.id(), refittedFleet.ships().getFirst().designId());
        var refittedState = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems())
                .shipDesigns(List.of(source, target)).fleets(List.of(refittedFleet))
                .shipyardLedger(ShipyardLedger.empty().materialReceipt(ship.id(), refitted)).build();
        var saves = new SaveGameManager(saveDirectory);
        var file = saves.save("refitted-ship-materials", refittedState, 1, "2027-01-01T08:00:00");
        var restored = saves.load(file.toFile()).toGameState(refittedState.turn(), refittedState.status());
        var restoredShip = restored.fleets().getFirst().ships().getFirst();
        var restoredDesign = restored.shipDesigns().stream().filter(item -> item.id().equals(restoredShip.designId()))
                .findFirst().orElseThrow();
        var restoredReceipt = restored.shipyardLedger().materialReceipts().get(ship.id());
        assertEquals(target.id(), restoredDesign.id());
        assertEquals(target.hullGeometry(), restoredDesign.hullGeometry());
        assertEquals(refitted, restoredReceipt);
        var wreck = SpaceDebrisField.fromDestroyedShip(restoredShip, restoredDesign, "sol", "DEEP_SPACE",
                "system_space", 0, null, restoredReceipt.allMaterialsKg(), restoredReceipt);
        assertEquals(refitted.frameMaterialsKg().get("formed_ship_structure_l10"),
                wreck.recoverableMaterialsKg().get("formed_ship_structure_l10"), 0.01);
        assertTrue(wreck.foreignApplicationIds().contains("ship_structure_forming"));
    }

    private static void assertHigherGradeSubstitutionReceipt(ShipDesign design,
            Map<String, Double> requiredMaterials, double frameMassKg) {
        var sources = new java.util.HashMap<>(requiredMaterials);
        double requiredAlLiMass = sources.get("formed_aluminum_lithium_2195_structure");
        sources.remove("formed_aluminum_lithium_2195_structure");
        sources.put("formed_aluminum_lithium_2195_structure_l10", requiredAlLiMass);
        var receipt = ShipyardMaterialReceipt.capture(design, sources);

        assertEquals(frameMassKg,
                receipt.frameMaterialsKg().get("formed_aluminum_lithium_2195_structure_l10"), 0.01);
        assertEquals(sources.values().stream().mapToDouble(Double::doubleValue).sum(),
                receipt.allMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 0.01);
        var ledger = ShipyardLedger.empty().materialReceipt("built-ship", receipt);
        assertEquals(receipt, ledger.materialReceipts().get("built-ship"));
        var order = new ShipConstructionOrder("material-order", "owner", design.id(), "sol", "earth", 0, 100,
                requiredMaterials, Map.of()).withProgress(25, requiredMaterials, sources, null, null);
        assertEquals(sources, order.consumedSourcesKg());

        var ship = new ShipInstance("built-ship", design.id(), "owner", 1000, 0, 0,
                Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS);
        var wreck = SpaceDebrisField.fromDestroyedShip(ship, design, "sol", "ORBITAL", "earth",
                0.5, null, receipt.allMaterialsKg());
        assertEquals(requiredAlLiMass * 0.5,
                wreck.recoverableMaterialsKg().get("formed_aluminum_lithium_2195_structure_l10"), 0.01);
    }
}
