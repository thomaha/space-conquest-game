package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.technology.DevelopmentDefinition;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Checks the modeled size-one lines against the supplied factory mass and workforce references. */
class FactoryReferenceScaleTest {
    @Test void machineryAndMachineToolsMatchTheirDailyOutputAndStaffingReferences() {
        var machinery = DevelopmentKnowledge.definition("machinery_manufacturing").generation(1);
        var tools = DevelopmentKnowledge.definition("machine_tool_manufacturing").generation(1);
        double toolProductivity = annualTonsPerWorker(tools,
                tools.recipe().outputsKg().keySet().iterator().next());

        assertEquals(250_000, machinery.recipe().outputsKg().get("machinery"));
        for (int level = 1; level <= 10; level++)
            assertEquals(650, DevelopmentKnowledge.definition("machinery_manufacturing")
                    .generation(level).recipe().workersPerBatch());
        assertEquals(450_000, machinery.recipe().work().energyKwhPerBatch());
        assertEquals(650, machinery.recipe().work().equipment().referenceOperators());
        assertEquals(java.util.Map.of("industrial_worker", 325, "technician", 163,
                "engineer", 97, "service_worker", 65),
                machinery.recipe().work().equipment().referenceWorkersByProfession());
        assertTrue(toolProductivity >= 3_000_000.0 / 1_500_000.0);
        assertTrue(toolProductivity <= 4_500_000.0 / 1_200_000.0);
        assertEquals(java.util.Map.of("industrial_worker", 280, "technician", 860,
                "engineer", 460, "service_worker", 400),
                tools.recipe().work().equipment().referenceWorkersByProfession());
    }

    @Test void electricArcAndAluminumLinesMatchTheirScaledConstructionReferences() {
        var furnace = DevelopmentKnowledge.definition("electric_arc_steelmaking").generation(1);
        var rolling = DevelopmentKnowledge.definition("steel_casting_rolling").generation(1);
        double steelCapacityKgPerYear = annualOutputKg(furnace, "crude_steel");
        double steelEquipmentRatio = (equipmentKg(furnace) + equipmentKg(rolling)) / steelCapacityKgPerYear;
        double steelFrameRatio = (materialKg(furnace, "refined_iron") + materialKg(rolling, "refined_iron"))
                / steelCapacityKgPerYear;
        double steelConcreteRatio = (materialKg(furnace, "precast_concrete")
                + materialKg(rolling, "precast_concrete")) / steelCapacityKgPerYear;

        assertInRange(steelEquipmentRatio, .04, .07);
        assertInRange(steelFrameRatio, .035, .055);
        assertInRange(steelConcreteRatio, .20, .35);

        var aluminum = DevelopmentKnowledge.definition("aluminum_refining").generation(1);
        double aluminumCapacityKgPerYear = annualOutputKg(aluminum, "refined_aluminum");
        var aluminumRecipe = aluminum.recipe();
        assertEquals(1_000_000, aluminumRecipe.outputsKg().get("refined_aluminum"));
        assertEquals(720, aluminumRecipe.workersPerBatch());
        assertEquals(13_500_000, aluminumRecipe.work().energyKwhPerBatch());
        assertEquals(562_500, aluminumRecipe.powerDrawKw());
        assertEquals(1.93, aluminumRecipe.inputsKg().get("alumina")
                / aluminumRecipe.outputsKg().get("refined_aluminum"), 0.000001);
        assertEquals(0.53, aluminumRecipe.inputsKg().get("carbon_anodes")
                / aluminumRecipe.outputsKg().get("refined_aluminum"), 0.000001);
        assertEquals(0.11, aluminumRecipe.outputsKg().get("carbon_anode_butts")
                / aluminumRecipe.outputsKg().get("refined_aluminum"), 0.000001);
        assertEquals(0.42, (aluminumRecipe.inputsKg().get("carbon_anodes")
                - aluminumRecipe.outputsKg().get("carbon_anode_butts"))
                / aluminumRecipe.outputsKg().get("refined_aluminum"), 0.000001);
        assertEquals(0.02, aluminumRecipe.inputsKg().get("cryolite")
                / aluminumRecipe.outputsKg().get("refined_aluminum"), 0.000001);
        assertEquals(0.012, aluminumRecipe.inputsKg().get("carbon")
                / aluminumRecipe.outputsKg().get("refined_aluminum"), 0.000001);
        assertEquals(0.35, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("alumina"));
        assertEquals(0.85, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("carbon_anodes"));
        assertEquals(0.04, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("cryolite"));
        assertEquals(java.util.Map.of("industrial_worker", 324, "technician", 216,
                "engineer", 72, "service_worker", 108),
                aluminumRecipe.work().equipment().referenceWorkersByProfession());
        assertRefineryWorkMatches(aluminumRecipe);
        assertInRange(materialKg(aluminum, "steel") / aluminumCapacityKgPerYear, .065, .13);
        assertInRange(materialKg(aluminum, "precast_concrete") / aluminumCapacityKgPerYear, .65, .85);
        assertInRange(equipmentKg(aluminum) / aluminumCapacityKgPerYear, .08, .13);
    }

    @Test void prebakedAnodeLineMatchesTheSmelterLoopReference() {
        var anode = DevelopmentKnowledge.definition("carbon_anode_manufacturing").generation(1).recipe();
        var refinery = DevelopmentKnowledge.definition("petrochemical_naphtha_preparation").generation(1).recipe();
        var cokeOven = DevelopmentKnowledge.definition("coke_production").generation(1).recipe();
        assertEquals(530_000, anode.outputsKg().get("carbon_anodes"));
        assertEquals(40_280, anode.outputsKg().get("carbon") + anode.outputsKg().get("hydrogen_gas"));
        assertEquals(267, anode.workersPerBatch());
        assertEquals(java.util.Map.of("industrial_worker", 134, "technician", 72,
                "engineer", 27, "service_worker", 34),
                anode.work().equipment().referenceWorkersByProfession());
        assertEquals(84_800, anode.work().energyKwhPerBatch());
        assertEquals(3_533, anode.powerDrawKw());
        assertEquals(0.45, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("petroleum_coke"));
        assertEquals(0.65, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("anode_pitch"));
        assertEquals(0.35, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("carbon_anode_butts"));
        assertEquals(0.50, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("natural_gas"));
        assertEquals(375_480, anode.inputsKg().get("petroleum_coke"));
        assertEquals(0.16, anode.inputsKg().get("anode_pitch") / 530_000, 0.000001);
        assertEquals(110_000.0 / 530_000, anode.inputsKg().get("carbon_anode_butts") / 530_000, 0.000001);
        assertEquals(24_422.0 / 530_000, anode.inputsKg().get("natural_gas") / 530_000, 0.000001);
        double nonFuelInputs = anode.inputsKg().entrySet().stream()
                .filter(entry -> !entry.getKey().equals("natural_gas"))
                .mapToDouble(java.util.Map.Entry::getValue).sum();
        assertEquals(nonFuelInputs, anode.outputsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum());
        assertEquals(50_000, refinery.outputsKg().get("petroleum_coke"));
        assertTrue(refinery.factory().byproductMaterialIds().contains("petroleum_coke"));
        assertEquals(23_400, cokeOven.outputsKg().get("anode_pitch"));
    }

    @Test void cryoliteLineMatchesIndustrialStaffingAndPowerScale() {
        var recipe = DevelopmentKnowledge.definition("cryolite_synthesis").generation(1).recipe();
        assertEquals(685_000, recipe.outputsKg().get("cryolite"));
        assertEquals(1_000, recipe.workersPerBatch());
        assertEquals(301_392, recipe.work().energyKwhPerBatch());
        assertEquals(12_558, recipe.powerDrawKw());
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 0.0);
    }

    @Test void rockSaltMiningMatchesConservativeMineCapacityBenchmark() {
        var mine = DevelopmentKnowledge.definition("rock_salt_mining").generation(1);
        var recipe = mine.recipe();
        assertEquals(822_000, recipe.outputsKg().get("rock_salt"));
        assertEquals(822_000, recipe.inputSources().getFirst().kgPerBatch());
        assertEquals(62, recipe.workersPerBatch());
        assertEquals(18_000, recipe.work().energyKwhPerBatch());
        assertEquals(750, recipe.powerDrawKw());
        assertInRange(annualTonsPerWorker(mine, "rock_salt"), 4_500, 5_500);
    }

    @Test void chloralkaliLineMatchesCapacityEnergyAndStoichiometricReferences() {
        var recipe = DevelopmentKnowledge.definition("caustic_soda_production").generation(1).recipe();
        assertEquals(1_000_000, recipe.outputsKg().get("caustic_soda"));
        assertEquals(885_000, recipe.outputsKg().get("chlorine_gas"));
        assertEquals(25_000, recipe.outputsKg().get("hydrogen_gas"));
        assertEquals(1_460_000, recipe.inputsKg().get("rock_salt"));
        assertEquals(450_000, recipe.inputsKg().get("purified_water"));
        assertEquals(recipe.inputsKg(), recipe.inputSources().stream().collect(java.util.stream.Collectors.toMap(
                ProcessInput::materialId, ProcessInput::kgPerBatch)));
        assertStaffing("caustic_soda_production", 180,
                java.util.Map.of("industrial_worker", 68, "technician", 63,
                        "engineer", 27, "service_worker", 22));
        assertEquals(2_400_000, recipe.work().energyKwhPerBatch());
        assertEquals(100_000, recipe.powerDrawKw());
        assertInRange(annualTonsPerWorker(DevelopmentKnowledge.definition("caustic_soda_production")
                .generation(1), "caustic_soda"), 1_900, 2_100);
        assertEquals(0.045, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("rock_salt"));
        assertEquals(0.45, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("caustic_soda"));
        assertEquals(0.28, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("chlorine_gas"));
        assertEquals(0.002, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("purified_water"));
        assertEquals(2.5, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("hydrogen_gas"));
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 0.0);
    }

    @Test void planetaryRollingLineMatchesHotRollingWorkAndYieldBenchmark() {
        var rolling = DevelopmentKnowledge.definition("steel_casting_rolling").generation(1);
        var recipe = rolling.recipe();
        assertEquals(80, recipe.workersPerBatch());
        assertEquals(java.util.Map.of("industrial_worker", 40, "technician", 20,
                "engineer", 8, "service_worker", 12), recipe.work().equipment().referenceWorkersByProfession());
        assertEquals(recipe.work().equipment().referenceWorkersByProfession(),
                recipe.work().equipment().workersByProfession(80));
        assertEquals(65_000, recipe.work().energyKwhPerBatch());
        assertEquals(2708, recipe.powerDrawKw());
        assertEquals(recipe.powerDrawKw(),
                recipe.factory().refinement("Rolling", recipe).powerDrawKw());
        assertEquals(1_040_000, recipe.inputsKg().get("crude_steel"));
        assertEquals(1_000_000, recipe.outputsKg().get("steel"));
        assertEquals(35_000, recipe.outputsKg().get("steel_scrap"));
        assertEquals(5_000, recipe.outputsKg().get("iron_oxide_dust"));
    }

    @Test void electronicsLineMatchesTenTonneDailyReferenceAndCrewMix() {
        var crew = java.util.Map.of("industrial_worker", 53, "technician", 52,
                "engineer", 30, "service_worker", 15);
        for (int level = 1; level <= 10; level++) {
            var levelRecipe = DevelopmentKnowledge.definition("electronics").generation(level).recipe();
            assertEquals(150, levelRecipe.workersPerBatch());
            assertEquals(crew, levelRecipe.work().equipment().referenceWorkersByProfession());
            assertEquals(10_000, levelRecipe.outputsKg().values().iterator().next());
        }
        var recipe = DevelopmentKnowledge.definition("electronics").generation(1).recipe();
        assertEquals(10_000, recipe.outputsKg().get("electronics"));
        assertEquals(150_000, recipe.work().energyKwhPerBatch());
        assertEquals(6_250, recipe.powerDrawKw());
        assertEquals(recipe.outputsKg(), IndustryRecipeCatalog.find("electronics").outputsKg());
    }

    @Test void solarPanelGenerationsMatchDailyOutputStaffingAndMassReference() {
        var crew = java.util.Map.of("industrial_worker", 540, "technician", 360,
                "engineer", 180, "service_worker", 120);
        for (int level = 1; level <= 10; level++) {
            var recipe = DevelopmentKnowledge.definition("solar_panel_manufacturing").generation(level).recipe();
            String panels = recipe.outputsKg().keySet().stream()
                    .filter(material -> material.startsWith("photovoltaic_panel_stock"))
                    .findFirst().orElseThrow();
            assertEquals(1_000_000, recipe.outputsKg().get(panels));
            assertEquals(1_200, recipe.workersPerBatch());
            assertEquals(crew, recipe.work().equipment().referenceWorkersByProfession());
            assertEquals(3_500_000, recipe.work().energyKwhPerBatch());
            assertEquals(145_833, recipe.powerDrawKw());
            assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                    recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1.0);
        }
        var levelOne = DevelopmentKnowledge.definition("solar_panel_manufacturing").generation(1);
        assertEquals(500_000, materialKg(levelOne, "steel"));
        assertEquals(100_000, equipmentKg(levelOne));
        assertEquals(2.60, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("photovoltaic_panel_stock"));
    }

    @Test void copperSmeltingAndElectrorefiningMatchCombinedReference() {
        var smelting = DevelopmentKnowledge.definition("copper_smelting").generation(1).recipe();
        var refining = DevelopmentKnowledge.definition("copper_refining").generation(1).recipe();
        var referenceCrew = java.util.Map.of("industrial_worker", 45, "technician", 30,
                "engineer", 12, "service_worker", 13);

        assertEquals(100, smelting.workersPerBatch());
        assertEquals(100, refining.workersPerBatch());
        assertEquals(referenceCrew, smelting.work().equipment().referenceWorkersByProfession());
        assertEquals(referenceCrew, refining.work().equipment().referenceWorkersByProfession());
        assertEquals(1_019_380, smelting.outputsKg().get("blister_copper"));
        assertEquals(smelting.outputsKg().get("blister_copper"), refining.inputsKg().get("blister_copper"));
        assertEquals(1_000_000, refining.outputsKg().get("refined_copper"));
        assertEquals(1_200_000, smelting.work().energyKwhPerBatch() + refining.work().energyKwhPerBatch());
        assertEquals(50_000, smelting.powerDrawKw() + refining.powerDrawKw());
        assertEquals(smelting.outputsKg(), IndustryRecipeCatalog.find("copper_smelting").outputsKg());
        assertEquals(refining.outputsKg(), IndustryRecipeCatalog.find("copper_refining").outputsKg());
    }

    @Test void naphthaPreparationMatchesOilRefineryReferenceAndSuppliesCracker() {
        var refinery = DevelopmentKnowledge.definition("petrochemical_naphtha_preparation").generation(1).recipe();
        var cracker = DevelopmentKnowledge.definition("petrochemical_steam_cracking").generation(1).recipe();

        assertEquals(18, refinery.workersPerBatch());
        assertEquals(java.util.Map.of("industrial_worker", 6, "technician", 6,
                "engineer", 3, "service_worker", 3), refinery.work().equipment().referenceWorkersByProfession());
        assertEquals(1_000_000, refinery.outputsKg().get("petrochemical_naphtha"));
        assertEquals(refinery.inputsKg().get("hydrocarbons"),
                refinery.refineryProcess().feedstockKgPerBatch(),
                "naphtha recovery must use the declared hydrocarbon batch");
        assertEquals(2_150_000, cracker.inputsKg().get("petrochemical_naphtha"));
        assertEquals(60_000, refinery.work().energyKwhPerBatch());
        assertEquals(2_500, refinery.powerDrawKw());
    }

    @Test void carbonBlackCrewMatchesReferenceSiteScaleAndRefineryProfile() {
        var recipe = DevelopmentKnowledge.definition("thermal_carbon_black").generation(1).recipe();
        var crew = java.util.Map.of("industrial_worker", 7, "technician", 4,
                "engineer", 2, "service_worker", 2);
        var referenceProfile = recipe.refineryProcess().profiles().getFirst().work();

        assertEquals(30_000, recipe.outputsKg().get("carbon_black"));
        assertEquals(5_000, recipe.outputsKg().get("hydrogen_gas"));
        assertEquals(15, recipe.workersPerBatch());
        assertEquals(crew, recipe.work().equipment().referenceWorkersByProfession());
        assertEquals(crew, referenceProfile.equipment().referenceWorkersByProfession());
        assertEquals(recipe.work().energyKwhPerBatch(), referenceProfile.energyKwhPerBatch());
        assertEquals(recipe.work().equipment().referenceOperators(), referenceProfile.equipment().referenceOperators());
    }

    @Test void crackerMatchesOlefinsAromaticsFuelGasAndResidueBenchmark() {
        var cracker = recipe("petrochemical_steam_cracking");
        assertEquals(2_150_000, cracker.inputsKg().get("petrochemical_naphtha"));
        assertEquals(800_000, cracker.inputsKg().get("purified_water"));
        assertEquals(1_000_000, cracker.outputsKg().get("ethylene")
                + cracker.outputsKg().get("propylene") + cracker.outputsKg().get("butadiene"));
        assertEquals(620_000, cracker.outputsKg().get("benzene"));
        assertEquals(380_000, cracker.outputsKg().get("cracker_heavy_fraction")
                + cracker.outputsKg().get("hydrogen_gas"));
        assertEquals(150_000, cracker.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                - cracker.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum());
    }

    @Test void suppliedProcessFamilyBenchmarksSetStaffingAndAlignOreFeed() {
        assertStaffing("copper_ore_mining", 225,
                java.util.Map.of("miner", 113, "technician", 67, "engineer", 23, "service_worker", 22));
        assertStaffing("copper_flotation", 225,
                java.util.Map.of("industrial_worker", 113, "technician", 67, "engineer", 23, "service_worker", 22));
        assertStaffing("neodymium_ore_extraction", 310,
                java.util.Map.of("industrial_worker", 140, "technician", 93, "engineer", 40, "service_worker", 37));
        assertStaffing("rare_earth_concentration", 310,
                java.util.Map.of("industrial_worker", 140, "technician", 93, "engineer", 40, "service_worker", 37));
        assertEquals(380_000, recipe("neodymium_ore_extraction").work().energyKwhPerBatch()
                + recipe("rare_earth_concentration").work().energyKwhPerBatch());
        assertEquals(10_000_000, recipe("neodymium_ore_extraction").outputsKg().get("neodymium_ore"));
        assertEquals(10_000_000, recipe("rare_earth_concentration").inputsKg().get("neodymium_ore"));
        assertEquals(150_000, recipe("rare_earth_concentration").outputsKg().get("rare_earth_concentrate"));
        assertEquals(12_947_000, recipe("rare_earth_concentration").outputsKg()
                .get("rare_earth_concentration_residue"));
        assertEquals(recipe("rare_earth_concentration").inputsKg().values().stream()
                        .mapToDouble(Double::doubleValue).sum(),
                recipe("rare_earth_concentration").outputsKg().values().stream()
                        .mapToDouble(Double::doubleValue).sum());

        assertStaffing("thorium_ore_mining", 2_480,
                java.util.Map.of("industrial_worker", 1_116, "technician", 744, "engineer", 322, "service_worker", 298));
        assertStaffing("monazite_concentration", 2_480,
                java.util.Map.of("industrial_worker", 1_116, "technician", 744, "engineer", 322, "service_worker", 298));
        assertEquals(80_000_000, recipe("monazite_concentration").inputsKg().get("thorium_ore"));
        assertEquals(1_200_000, recipe("monazite_concentration").outputsKg().get("monazite_concentrate"));
        assertEquals(81_825_000, recipe("monazite_concentration").outputsKg()
                .get("monazite_concentration_residue"));
        assertEquals(recipe("monazite_concentration").inputsKg().values().stream()
                        .mapToDouble(Double::doubleValue).sum(),
                recipe("monazite_concentration").outputsKg().values().stream()
                        .mapToDouble(Double::doubleValue).sum());

        assertStaffing("ammonia_synthesis", 180,
                java.util.Map.of("industrial_worker", 63, "technician", 63, "engineer", 31, "service_worker", 23));
        var ammonia = recipe("ammonia_synthesis");
        assertEquals(1_000_000, ammonia.outputsKg().get("ammonia"));
        assertEquals(650_000, ammonia.work().energyKwhPerBatch());
        assertEquals(27_083, ammonia.powerDrawKw());
        assertEquals(ammonia.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                ammonia.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum());
        assertStaffing("industrial_ammonia_synthesis", 9,
                java.util.Map.of("industrial_worker", 3, "technician", 3, "engineer", 2, "service_worker", 1));
        assertStaffing("sulfuric_acid_production", 180,
                java.util.Map.of("industrial_worker", 63, "technician", 63, "engineer", 31, "service_worker", 23));
        var acid = recipe("sulfuric_acid_production");
        assertEquals(1_500_000, acid.outputsKg().get("sulfuric_acid"));
        assertEquals(300_000, acid.work().energyKwhPerBatch());
        assertEquals(12_500, acid.powerDrawKw());
        assertEquals(acid.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                acid.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum());
        assertRefineryWorkMatches(acid);
        var polymerCrew = java.util.Map.of("industrial_worker", 88, "technician", 77,
                "engineer", 33, "service_worker", 22);
        assertStaffing("polyethylene_polymerization", 220, polymerCrew);
        assertStaffing("polypropylene_polymerization", 220, polymerCrew);
        for (var polymerId : java.util.List.of("polyethylene_polymerization", "polypropylene_polymerization")) {
            var polymer = recipe(polymerId);
            var product = polymerId.startsWith("polyethylene") ? "polyethylene" : "polypropylene";
            assertEquals(500_000, polymer.outputsKg().get(product));
            assertEquals(12_000, polymer.outputsKg().get(product + "_scrap"));
            assertEquals(515_000, polymer.inputsKg().get(product.equals("polyethylene") ? "ethylene" : "propylene"));
            assertEquals(8_000, polymer.inputsKg().get("hydrogen_gas"));
            assertEquals(2_500, polymer.inputsKg().get("hydrocarbons"));
            assertEquals(625_000, polymer.work().energyKwhPerBatch());
            assertEquals(26_042, polymer.powerDrawKw());
            assertEquals(13_500, polymer.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                    - polymer.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum());
            assertRefineryWorkMatches(polymer);
        }
        assertStaffing("petrochemical_steam_cracking", 260,
                java.util.Map.of("industrial_worker", 91, "technician", 91, "engineer", 44, "service_worker", 34));
        assertEquals(2_450_000, recipe("petrochemical_steam_cracking").work().energyKwhPerBatch());
        assertEquals(102_083, recipe("petrochemical_steam_cracking").powerDrawKw());

        assertStaffing("cement_clinker_production", 100,
                java.util.Map.of("industrial_worker", 50, "technician", 25, "engineer", 10, "service_worker", 15));
        assertStaffing("cement_grinding", 40,
                java.util.Map.of("industrial_worker", 20, "technician", 10, "engineer", 4, "service_worker", 6));
        assertStaffing("industrial_glass_manufacturing", 210,
                java.util.Map.of("industrial_worker", 105, "technician", 53, "engineer", 21, "service_worker", 31));
        var glass = recipe("industrial_glass_manufacturing");
        assertEquals(600_000, glass.outputsKg().get("industrial_glass"));
        assertEquals(670_000, glass.work().energyKwhPerBatch());
        assertEquals(27_917, glass.powerDrawKw());
        assertEquals(glass.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                glass.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum());
        assertRefineryWorkMatches(glass);
        assertStaffing("ceramic_synthesis", 320,
                java.util.Map.of("industrial_worker", 144, "technician", 96, "engineer", 48, "service_worker", 32));
        var ceramics = recipe("ceramic_synthesis");
        assertEquals(250_000, ceramics.outputsKg().get("industrial_ceramics"));
        assertEquals(545_000, ceramics.work().energyKwhPerBatch());
        assertEquals(22_708, ceramics.powerDrawKw());
        assertEquals(ceramics.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                ceramics.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum());
        assertStaffing("machinery_scrap_sorting", 1, java.util.Map.of("industrial_worker", 1));
    }

    private static IndustryRecipeCatalog.Recipe recipe(String applicationId) {
        return DevelopmentKnowledge.definition(applicationId).generation(1).recipe();
    }

    @Test void limestoneQuarryAndPigIronMatchTheirDailyWorkforceBenchmarks() {
        var quarry = DevelopmentKnowledge.definition("limestone_quarrying").generation(1).recipe();
        assertEquals(2_000_000, quarry.outputsKg().get("limestone"));
        assertEquals(2_000_000, quarry.inputSources().getFirst().kgPerBatch());
        assertEquals(45, quarry.workersPerBatch());
        assertStaffing("limestone_quarrying", 45,
                java.util.Map.of("miner", 25, "technician", 12, "engineer", 4, "service_worker", 4));
        assertEquals(16_000, quarry.work().energyKwhPerBatch());
        assertEquals(667, quarry.powerDrawKw());

        var pigIron = DevelopmentKnowledge.definition("pyro_iron_smelting").generation(1).recipe();
        assertEquals(1_000_000, pigIron.outputsKg().get("pig_iron"), 1_500);
        assertStaffing("pyro_iron_smelting", 385,
                java.util.Map.of("industrial_worker", 202, "technician", 110,
                        "engineer", 33, "service_worker", 40));
        assertEquals(140_000, pigIron.work().energyKwhPerBatch());
        assertEquals(5_833, pigIron.powerDrawKw());
    }

    @Test void electronicGradeSiliconStaffingAndEnergyMatchTheHundredTonneScale() {
        var recipe = DevelopmentKnowledge.definition("polysilicon_refining").generation(1).recipe();
        assertEquals(100_000, recipe.outputsKg().get("silicon"));
        assertEquals(60, recipe.workersPerBatch());
        assertEquals(5_500_000, recipe.work().energyKwhPerBatch());
        assertEquals(229_167, recipe.powerDrawKw());
        assertEquals(java.util.Map.of("industrial_worker", 15, "technician", 24,
                "engineer", 15, "service_worker", 6),
                recipe.work().equipment().referenceWorkersByProfession());
    }

    private static void assertStaffing(String applicationId, int total,
                                       java.util.Map<String, Integer> expectedCrew) {
        var recipe = recipe(applicationId);
        assertEquals(total, recipe.workersPerBatch(), applicationId + " recipe staff");
        assertEquals(total, recipe.work().equipment().referenceOperators(), applicationId + " reference crew");
        assertEquals(expectedCrew, recipe.work().equipment().referenceWorkersByProfession(), applicationId + " crew mix");
    }

    private static void assertRefineryWorkMatches(IndustryRecipeCatalog.Recipe recipe) {
        var profile = recipe.refineryProcess().profiles().getFirst();
        assertEquals(recipe.work().energyKwhPerBatch(), profile.work().energyKwhPerBatch());
        assertEquals(recipe.work().equipment().referenceOperators(), profile.work().equipment().referenceOperators());
        assertEquals(recipe.work().equipment().referenceWorkersByProfession(),
                profile.work().equipment().referenceWorkersByProfession());
    }

    @Test void integratedSteelRouteMatchesItsCombinedConstructionReference() {
        var route = java.util.List.of("coke_production", "pyro_iron_smelting", "alloy_steel", "steel_casting_rolling")
                .stream().map(id -> DevelopmentKnowledge.definition(id).generation(1)).toList();
        double annualSteelKg = annualOutputKg(route.getLast(), "steel");
        double equipmentRatio = route.stream().mapToDouble(FactoryReferenceScaleTest::equipmentKg).sum() / annualSteelKg;
        double structuralSteelRatio = route.stream()
                .mapToDouble(generation -> materialKg(generation, "refined_iron")).sum() / annualSteelKg;
        double concreteRatio = route.stream()
                .mapToDouble(generation -> materialKg(generation, "precast_concrete")).sum() / annualSteelKg;

        assertInRange(equipmentRatio, .06, .10);
        assertInRange(structuralSteelRatio, .05, .08);
        assertInRange(concreteRatio, .30, .50);
    }

    private static double annualTonsPerWorker(DevelopmentDefinition.Generation generation, String outputId) {
        return annualOutputKg(generation, outputId)
                / 1000.0 / generation.recipe().workersPerBatch();
    }

    private static double annualOutputKg(DevelopmentDefinition.Generation generation, String outputId) {
        var work = generation.recipe().work();
        double batchesPerDay = work.equipment().workUnitsPerDay() / work.workPerBatch();
        return generation.recipe().outputsKg().get(outputId) * batchesPerDay * 365.0;
    }

    private static double materialKg(DevelopmentDefinition.Generation generation, String materialId) {
        return generation.size(1).materialsKg().getOrDefault(materialId, 0.0);
    }

    private static double equipmentKg(DevelopmentDefinition.Generation generation) {
        return generation.size(1).equipment().stream()
                .mapToDouble(DevelopmentDefinition.EquipmentNeed::quantityKg).sum();
    }

    private static void assertInRange(double actual, double minimum, double maximum) {
        assertTrue(actual >= minimum && actual <= maximum,
                "Expected " + actual + " to be within " + minimum + "–" + maximum + " t per annual tonne");
    }
}
