package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtisanalGoldMiningCalibrationTest {
    @Test
    void artisanalAggregateQuarryUsesGlobalReferenceAndLocalDeposits() throws Exception {
        var artisanal = IndustryRecipeCatalog.find("artisanal_construction_aggregate_quarrying");
        var industrial = IndustryRecipeCatalog.find("construction_aggregate_quarrying");
        assertNotNull(artisanal);
        assertNotNull(industrial);
        assertEquals("miner", artisanal.work().equipment().operatorProfession());
        assertEquals(13_500_000, artisanal.work().equipment().referenceOperators());
        assertEquals(1_100_000_000, artisanal.outputsKg().get("construction_aggregate") * 365 / 1_000, 1);
        assertEquals(1, artisanal.work().energyKwhPerBatch());
        assertTrue(artisanal.powerDrawKw() < 0.1);
        assertEquals(artisanal.outputsKg().get("construction_aggregate"), artisanal.inputSources().stream()
                .filter(source -> source.source() == ProcessInput.Source.DEPOSIT)
                .filter(source -> source.materialId().equals("construction_aggregate"))
                .mapToDouble(ProcessInput::kgPerBatch).sum(), 1e-3);
        double artisanalTonnesPerMinerYear = artisanal.outputsKg().get("construction_aggregate") * 365
                / 1_000 / artisanal.work().equipment().referenceOperators();
        double industrialTonnesPerMinerYear = industrial.outputsKg().get("construction_aggregate") * 365
                / 1_000 / industrial.work().equipment().referenceOperators();
        assertTrue(industrialTonnesPerMinerYear / artisanalTonnesPerMinerYear > 40);

        var technology = DataModelLoader.loadTechnologies().stream()
                .filter(value -> value.id().equals("artisanal_and_small_scale_mining"))
                .findFirst().orElseThrow();
        assertTrue(technology.baselineApplications().contains("artisanal_construction_aggregate_quarrying"));
    }

    @Test
    void artisanalSandAndGravelFeedsSeparateScreeningRouteIntoConcreteAggregate() throws Exception {
        var artisanal = IndustryRecipeCatalog.find("artisanal_sand_gravel_extraction");
        var screening = IndustryRecipeCatalog.find("sand_gravel_screening");
        var concrete = IndustryRecipeCatalog.find("precast_concrete_manufacturing");
        assertNotNull(artisanal);
        assertNotNull(screening);
        assertNotNull(concrete);
        assertEquals("miner", artisanal.work().equipment().operatorProfession());
        assertEquals(4_000_000, artisanal.work().equipment().referenceOperators());
        double annualArtisanalTonnes = artisanal.outputsKg().get("sand_gravel") * 365 / 1_000;
        assertEquals(1_100_000_000, annualArtisanalTonnes, 1);
        assertEquals(275, annualArtisanalTonnes / artisanal.work().equipment().referenceOperators(), 0.001);
        assertEquals(artisanal.outputsKg().get("sand_gravel"), artisanal.inputSources().stream()
                .filter(source -> source.source() == ProcessInput.Source.DEPOSIT)
                .filter(source -> source.materialId().equals("sand_gravel"))
                .mapToDouble(ProcessInput::kgPerBatch).sum(), 0.001);

        assertEquals(annualArtisanalTonnes * 1_000 / 365, screening.inputsKg().get("sand_gravel"), 0.001);
        assertEquals(annualArtisanalTonnes * 1_000 / 365, screening.outputsKg().get("construction_aggregate"), 0.001);
        assertEquals("industrial_worker", screening.work().equipment().operatorProfession());
        assertEquals(100_000, screening.work().equipment().referenceOperators());
        assertEquals(1, screening.work().energyKwhPerBatch() / (screening.inputsKg().get("sand_gravel") / 1_000), 1e-9);
        assertTrue(screening.inputSources().stream().anyMatch(source -> source.source() == ProcessInput.Source.MARKET
                && source.materialId().equals("sand_gravel")));
        assertEquals(775_000, concrete.inputsKg().get("construction_aggregate"));

        var materials = DataModelLoader.loadMaterials();
        var naturalSand = materials.stream().filter(material -> material.id().equals("sand_gravel")).findFirst().orElseThrow();
        var gradedAggregate = materials.stream().filter(material -> material.id().equals("construction_aggregate")).findFirst().orElseThrow();
        assertEquals(gradedAggregate.composition(), naturalSand.composition());
        assertTrue(DataModelLoader.loadSolarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth"))
                .anyMatch(planet -> planet.resources().contains("sand_gravel")));
        var artisanalTechnology = DataModelLoader.loadTechnologies().stream()
                .filter(value -> value.id().equals("artisanal_and_small_scale_mining")).findFirst().orElseThrow();
        var constructionTechnology = DataModelLoader.loadTechnologies().stream()
                .filter(value -> value.id().equals("construction_material_quarrying")).findFirst().orElseThrow();
        assertTrue(artisanalTechnology.baselineApplications().contains("artisanal_sand_gravel_extraction"));
        assertTrue(constructionTechnology.baselineApplications().contains("sand_gravel_screening"));
    }

    @Test
    void artisanalTungstenRouteUsesGlobalWorkforceAndExistingBeneficiation() throws Exception {
        var artisanal = IndustryRecipeCatalog.find("artisanal_tungsten_ore_extraction");
        var industrial = IndustryRecipeCatalog.find("tungsten_ore_extraction");
        var beneficiation = IndustryRecipeCatalog.find("tungsten_beneficiation");
        assertNotNull(artisanal);
        assertNotNull(industrial);
        assertNotNull(beneficiation);
        assertEquals("miner", artisanal.work().equipment().operatorProfession());
        assertEquals(75_000, artisanal.work().equipment().referenceOperators());
        assertEquals(artisanal.outputsKg().get("tungsten_ore"), artisanal.inputSources().stream()
                .filter(source -> source.source() == ProcessInput.Source.DEPOSIT)
                .filter(source -> source.materialId().equals("tungsten_ore"))
                .mapToDouble(ProcessInput::kgPerBatch).sum(), 1e-3);

        var ore = DataModelLoader.loadMaterials().stream()
                .filter(material -> material.id().equals("tungsten_ore"))
                .findFirst().orElseThrow();
        double assay = ore.composition().get("W") / 100;
        double concentrateW = OreAssay.standard("tungsten_concentrate").elementsKg(
                beneficiation.outputsKg().get("tungsten_concentrate")).get("W");
        double recovery = concentrateW / (beneficiation.inputsKg().get("tungsten_ore") * assay);
        double annualASMProductionTonnes = artisanal.outputsKg().get("tungsten_ore") * 365 * assay * recovery / 1_000;
        double artisanalTonnesPerMinerYear = annualASMProductionTonnes
                / artisanal.work().equipment().referenceOperators();
        double industrialTonnesPerMinerYear = industrial.outputsKg().get("tungsten_ore") * 365 * assay * recovery
                / 1_000 / industrial.work().equipment().referenceOperators();
        assertEquals(10_000, annualASMProductionTonnes, 0.1);
        assertEquals(0.13333, artisanalTonnesPerMinerYear, 0.0001);
        assertTrue(industrialTonnesPerMinerYear / artisanalTonnesPerMinerYear > 40);

        var technology = DataModelLoader.loadTechnologies().stream()
                .filter(value -> value.id().equals("artisanal_and_small_scale_mining"))
                .findFirst().orElseThrow();
        assertTrue(technology.baselineApplications().contains("artisanal_tungsten_ore_extraction"));
    }

    @Test
    void artisanalAndIndustrialRoutesShareOneCalibratedGoldFlow() throws Exception {
        var industrial = IndustryRecipeCatalog.find("gold_mining");
        var artisanal = IndustryRecipeCatalog.find("artisanal_gold_mining");
        var recovery = IndustryRecipeCatalog.find("gold_primary_recovery");
        var refining = IndustryRecipeCatalog.find("gold_refining");

        assertNotNull(industrial);
        assertNotNull(artisanal);
        assertNotNull(recovery);
        assertNotNull(refining);
        assertTrue(industrial.work().equipment().referenceOperators() > 0);
        assertTrue(artisanal.work().equipment().referenceOperators()
                > industrial.work().equipment().referenceOperators());
        assertTrue(artisanal.factory().investmentCredits() < industrial.factory().investmentCredits());
        assertEquals("miner", artisanal.work().equipment().operatorProfession());
        assertEquals(17_500_000, artisanal.work().equipment().referenceOperators());
        assertEquals(artisanal.outputsKg().get("gold_ore"), artisanal.inputSources().stream()
                .filter(source -> source.source() == ProcessInput.Source.DEPOSIT)
                .filter(source -> source.materialId().equals("gold_ore"))
                .mapToDouble(ProcessInput::kgPerBatch).sum(), 1e-6);

        double combinedOrePerDay = industrial.outputsKg().get("gold_ore")
                + artisanal.outputsKg().get("gold_ore");
        assertEquals(combinedOrePerDay, recovery.inputsKg().get("gold_ore"), 1e-3);
        assertEquals(recovery.outputsKg().get("gold_silver_dore"),
                refining.inputsKg().get("gold_silver_dore"), 1e-6);

        double goldTonnesPerYear = refining.outputsKg().get("gold") * 365 / 1_000;
        double artisanalShare = artisanal.outputsKg().get("gold_ore") / combinedOrePerDay;
        assertEquals(3672, goldTonnesPerYear, 0.01);
        assertEquals(734.4, goldTonnesPerYear * artisanalShare, 0.01);
        assertEquals(2937.6, goldTonnesPerYear * (1 - artisanalShare), 0.01);
        double artisanalGoldKgPerMinerYear = goldTonnesPerYear * 1_000 * artisanalShare
                / artisanal.work().equipment().referenceOperators();
        double industrialGoldKgPerMinerYear = goldTonnesPerYear * 1_000 * (1 - artisanalShare)
                / industrial.work().equipment().referenceOperators();
        assertEquals(0.04197, artisanalGoldKgPerMinerYear, 0.0001);
        assertEquals(3.5, industrialGoldKgPerMinerYear, 0.01);
        assertTrue(industrialGoldKgPerMinerYear / artisanalGoldKgPerMinerYear > 80);

        var technology = DataModelLoader.loadTechnologies().stream()
                .filter(value -> value.id().equals("artisanal_and_small_scale_mining"))
                .findFirst().orElseThrow();
        assertTrue(technology.baselineApplications().contains("artisanal_gold_mining"));
        assertTrue(technology.requiredTechnologies().contains("industrial_production"));
    }

    @Test
    void artisanalCopperCobaltRouteUsesGlobalLaborAndOutputReference() throws Exception {
        var artisanal = IndustryRecipeCatalog.find("artisanal_copper_cobalt_mining");
        assertNotNull(artisanal);
        assertEquals("miner", artisanal.work().equipment().operatorProfession());
        assertEquals(175_000, artisanal.work().equipment().referenceOperators());
        assertTrue(artisanal.factory().investmentCredits() < 100);

        double orePerDay = artisanal.outputsKg().get("copper_cobalt_ore");
        assertEquals(orePerDay, artisanal.inputSources().stream()
                .filter(source -> source.source() == ProcessInput.Source.DEPOSIT)
                .filter(source -> source.materialId().equals("copper_cobalt_ore"))
                .mapToDouble(ProcessInput::kgPerBatch).sum(), 1e-6);

        var ore = DataModelLoader.loadMaterials().stream()
                .filter(material -> material.id().equals("copper_cobalt_ore"))
                .findFirst().orElseThrow();
        double richCobaltGrade = ore.depositAssays().stream()
                .mapToDouble(assay -> assay.massPercent().getOrDefault("Co", 0.0))
                .max().orElseThrow() / 100.0;
        double standardCobaltGrade = ore.composition().get("Co") / 100.0;
        double richAssayCobaltTonnes = orePerDay * 365 * richCobaltGrade / 1_000;
        double standardAssayCobaltTonnes = orePerDay * 365 * standardCobaltGrade / 1_000;
        assertEquals(10_000, standardAssayCobaltTonnes, 0.1);
        assertEquals(57.14, standardAssayCobaltTonnes * 1_000
                / artisanal.work().equipment().referenceOperators(), 0.02);
        assertTrue(richAssayCobaltTonnes > standardAssayCobaltTonnes);

        var technology = DataModelLoader.loadTechnologies().stream()
                .filter(value -> value.id().equals("artisanal_and_small_scale_mining"))
                .findFirst().orElseThrow();
        assertTrue(technology.baselineApplications().contains("artisanal_copper_cobalt_mining"));
    }

    @Test
    void artisanalTinRouteUsesGlobalShareAndLowerMinerProductivity() throws Exception {
        var artisanal = IndustryRecipeCatalog.find("artisanal_tin_ore_extraction");
        var industrial = IndustryRecipeCatalog.find("tin_ore_extraction");
        var concentration = IndustryRecipeCatalog.find("tin_ore_concentration");
        assertNotNull(artisanal);
        assertNotNull(industrial);
        assertNotNull(concentration);
        assertEquals("miner", artisanal.work().equipment().operatorProfession());
        assertEquals(artisanal.outputsKg().get("tin_ore"), artisanal.inputSources().stream()
                .filter(source -> source.source() == ProcessInput.Source.DEPOSIT)
                .filter(source -> source.materialId().equals("tin_ore"))
                .mapToDouble(ProcessInput::kgPerBatch).sum(), 1e-6);

        var tinOre = DataModelLoader.loadMaterials().stream()
                .filter(material -> material.id().equals("tin_ore"))
                .findFirst().orElseThrow();
        double assay = tinOre.composition().get("Sn") / 100.0;
        double recovery = concentration.outputsKg().get("tin_concentrate")
                * 0.70 / (concentration.inputsKg().get("tin_ore") * assay);
        double annualTinTonnes = artisanal.outputsKg().get("tin_ore") * 365 * assay * recovery / 1_000;
        double artisanalTinTonnesPerMiner = annualTinTonnes
                / artisanal.work().equipment().referenceOperators();
        double industrialTinTonnesPerMiner = industrial.outputsKg().get("tin_ore") * 365
                * assay * recovery / 1_000 / industrial.work().equipment().referenceOperators();
        assertEquals(73_500, annualTinTonnes, 0.1);
        assertEquals(400_000, artisanal.work().equipment().referenceOperators());
        assertEquals(0.18375, artisanalTinTonnesPerMiner, 1e-5);
        assertTrue(industrialTinTonnesPerMiner / artisanalTinTonnesPerMiner > 90);

        var technology = DataModelLoader.loadTechnologies().stream()
                .filter(value -> value.id().equals("artisanal_and_small_scale_mining"))
                .findFirst().orElseThrow();
        assertTrue(technology.baselineApplications().contains("artisanal_tin_ore_extraction"));
    }
}
