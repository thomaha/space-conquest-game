package com.spaceconquest.control;

import com.spaceconquest.control.command.BuildDevelopedFactoryCommand;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FactoryDevelopmentCoverageTest {
    @TempDir Path directory;
    private static final Set<String> MIGRATED = Set.of(
            "graphite_purification", "fuel_fusion_pellets", "cannon_ammunition_mfg", "chromium_ore_mining",
            "superconducting_cuprates",
            "nickel_refining",
            "nickel_ore_mining", "synthesis_metamaterials",
            "synthesis_metallic_hydrogen", "lead_ore_extraction",
            "magnesium_ore_extraction", "tin_ore_extraction",
            "zinc_ore_extraction",
            "nitrogen_gas_extraction", "helium_3_extraction", "lead_refining",
            "magnesium_refining", "tin_refining", "zinc_refining",
            "graphene_fabrication",
            "nanotube_fabrication", "silicon_carbide_synthesis", "aerogel_fabrication", "ceramic_synthesis",
            "cryogenic_insulator_fabrication", "radiation_hardened_semiconductor_fabrication", "guided_missile_mfg",
            "synthesis_quantum_spin_glass", "mass_driver_ammunition_mfg", "kinetic_pd_ammunition_mfg",
            "synthesis_monomolecular_wire", "plasmonic_alloy_synthesis", "synthesis_antimatter_cells");

    @Test void everyDevelopedProductionApplicationDeclaresMachineryAndAllTenSizes() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        var materials = DataModelLoader.loadMaterials();
        DevelopmentCatalogValidation.validate(catalog, materials);
        for (var foundation : catalog) for (var app : foundation.applications()) {
            if (app.productionRecipe() == null || app.development() == null) continue;
            assertNotNull(app.development(), app.id());
            for (var generation : app.development().generations()) {
                if (generation.recipe() == null || !generation.facility()) continue;
                assertNotNull(generation.recipe(), app.id());
                if (generation.level() > 0) assertFalse(generation.equipment().isEmpty(), app.id());
                if (generation.level() == 1) assertFalse(generation.researchRequirements().containsKey(app.id()), app.id());
                for (int size = 1; size <= 10; size++) {
                    var bill = generation.size(size); double scale = FactorySizing.multiplier(size);
                    assertNotNull(bill, app.id() + " size " + size);
                    generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * scale, bill.materialsKg().get(id), 1e-7));
                    if (!bill.equipment().isEmpty()) assertEquals(generation.size(1).equipment().getFirst().quantityKg() * scale,
                            bill.equipment().getFirst().quantityKg(), 1e-7);
                }
            }
        }
    }

    @Test void declaredFactoryConstructionRecoveryRoutesConserveTheirMaterialAssay() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        var materials = DataModelLoader.loadMaterials();
        DevelopmentCatalogValidation.validate(catalog, materials);
        int checked = 0;
        for (var technology : catalog) for (var application : technology.applications()) {
            if (application.development() == null) continue;
            for (var generation : application.development().generations()) {
                if (!generation.facility()) continue;
                assertTrue(generation.constructionRecoveryProfiles().keySet().stream().allMatch(source ->
                        generation.size(1).materialsKg().keySet().stream().anyMatch(required ->
                                MaterialGradePolicy.qualifyingMaterialIds(required, materials).contains(source))), application.id());
                checked++;
            }
        }
        assertTrue(checked > 0, "Expected application-defined factory recovery routes");
        var steelProfile = catalog.stream().flatMap(t -> t.applications().stream()).filter(a -> a.development() != null)
                .flatMap(a -> a.development().generations().stream()).filter(g -> g.constructionRecoveryProfiles().containsKey("steel"))
                .map(g -> g.constructionRecoveryProfiles().get("steel")).findFirst().orElseThrow();
        assertEquals(Map.of("steel_scrap", 0.92), steelProfile.outputsKgPerInputKg());
        assertEquals(0.08, steelProfile.residualKgPerInputKg(), 1e-12);
        var acidProfile = catalog.stream().flatMap(t -> t.applications().stream()).filter(a -> a.development() != null)
                .flatMap(a -> a.development().generations().stream()).filter(g -> g.constructionRecoveryProfiles().containsKey("sulfuric_acid"))
                .map(g -> g.constructionRecoveryProfiles().get("sulfuric_acid")).findFirst().orElseThrow();
        assertTrue(acidProfile.outputsKgPerInputKg().isEmpty());
        assertEquals(1, acidProfile.residualKgPerInputKg(), 1e-12);
    }

    @Test void constructionBillAndDeclaredRecoveryRoutesAreCapturedInFactoryQuote() throws Exception {
        var state = world();
        var quote = build("uranium_groundwater_extraction", 1, null).quote(state);
        assertTrue(quote.valid(), quote.blocker());
        var installation = quote.equipment().installation();
        var generation = DevelopmentKnowledge.definition("uranium_groundwater_extraction").generation(1);
        assertEquals(generation.size(1).materialsKg(), installation.embodiedMaterialsKg());
        assertEquals(generation.constructionRecoveryProfiles().entrySet().stream().collect(java.util.stream.Collectors.toMap(
                Map.Entry::getKey, entry -> entry.getValue().outputsKgPerInputKg())),
                installation.constructionRecoveryOutputsKgPerInputKg());
        assertEquals(generation.constructionRecoveryProfiles().entrySet().stream().collect(java.util.stream.Collectors.toMap(
                Map.Entry::getKey, entry -> entry.getValue().residualKgPerInputKg())),
                installation.constructionRecoveryResidualKgPerInputKg());
    }

    @Test void factoryConstructionCanRequireSupportAboveItsOwnGeneration() throws Exception {
        var state = world();
        var insufficient = state.toBuilder().developmentKnowledge(DevelopmentKnowledge.empty()
                .learn("owner", "electronics", 1)).build();
        var blocked = build("methalox_rocket_engines", 1, null).quote(insufficient);
        assertEquals("Missing construction supporting levels", blocked.blocker());

        var sufficient = state.toBuilder().developmentKnowledge(DevelopmentKnowledge.empty()
                .learn("owner", "electronics", 2)).build();
        var eligible = build("methalox_rocket_engines", 1, null).quote(sufficient);
        assertTrue(eligible.valid(), eligible.blocker());
    }

    @Test void migratedFactoriesQuoteCapacityPowerAndPhysicalBillsAtEverySize() throws Exception {
        var state = world();
        for (String app : MIGRATED) {
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            ProductionWork.Quote baseline = null;
            for (int size = 1; size <= 10; size++) {
                var quote = build(app, size, null).quote(state); double scale = FactorySizing.multiplier(size);
                assertTrue(quote.valid(), app + ": " + quote.blocker());
                for (var need : generation.size(1).equipment()) {
                    assertEquals(need.quantityKg() * scale, qualifyingToolKg(quote.materialsKg(), need.minimumLevel()),
                            1e-7, app + " tool level " + need.minimumLevel());
                }
                assertEquals(generation.size(1).constructionWork() * scale, quote.work(), 1e-7);
                var equipment = quote.equipment();
                var facility = new IndustrialFacility(app, site(app), app, "owner", IndustrialFacility.PUBLIC_STATE, 1,
                        Math.toIntExact(equipment.referenceCrew()), equipment.operatorProfession(), false, 0, equipment);
                var work = ProductionWork.quote(state, facility, facility.allocatedWorkers());
                if (size == 1) { baseline = work; assertTrue(work.batchesPerDay() > 0, app + ": " + work.blocker()); }
                assertEquals(baseline.batchesPerDay() * scale, work.batchesPerDay(), 1e-7, app + ": " + work.blocker());
                assertEquals(baseline.energyKwh() * scale, work.energyKwh(), 1e-5);
                assertEquals(generation.equipmentTemplate(app).ratedWorkPerDay() * scale, equipment.ratedWorkPerDay(), 1e-7);
            }
            assertFalse(build(app, 11, null).validate(state));
            assertFalse(build(app, 1, null).validate(withoutTools(state)));
            var owner = state.empires().getFirst();
            var unknown = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                    owner.treasuryCredits(), 0, owner.controlledSystemIds(), List.of(), Map.of(),
                    owner.unlockedTechIds().stream().filter(id -> !id.equals(app)).toList(), List.of())));
            assertFalse(build(app, 1, null).validate(unknown), app);
        }
    }

    @Test void constructionQuoteCapturesMachineryForThePendingProjectAndReload() throws Exception {
        var state = world();
        var command = build("uranium_groundwater_extraction", 1, null);
        var quote = command.quote(state);
        assertTrue(quote.valid(), quote.blocker());
        for (var need : DevelopmentKnowledge.definition("uranium_groundwater_extraction").generation(1).size(1).equipment())
            assertEquals(need.quantityKg(), qualifyingToolKg(quote.materialsKg(), need.minimumLevel()), 1e-8);

        state = command.apply(state);
        var project = state.expansionProjects().getFirst();
        assertNotNull(project.targetEquipment());
        assertEquals(quote.equipment().installation(), project.targetEquipment().installation());

        var manager = new SaveGameManager(directory);
        var file = manager.save("factory-development", state, 1, GameClock.START_TIME.toString());
        var restored = manager.load(file.toFile()).toGameState(state.turn(), state.status());
        assertEquals(state.expansionProjects(), restored.expansionProjects());
        assertEquals(state.commercialHubs(), restored.commercialHubs());
    }

    private double qualifyingToolKg(Map<String, Double> bill, int minimumLevel) {
        var tools = MaterialGradePolicy.qualifyingMaterialIds("metalworking_tools_l" + minimumLevel, materials());
        return tools.stream().mapToDouble(id -> bill.getOrDefault(id, 0.0)).sum();
    }
    private boolean isMetalworkingMaterial(String id) {
        return materials().stream().anyMatch(material -> material.id().equals(id)
                && material.equipment() != null && "metalworking".equals(material.equipment().type()));
    }
    private List<Material> materials() {
        try { return DataModelLoader.loadMaterials(); }
        catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
    }
    private String site(String app) { return "zero_g_platinum".equals(app) ? "micro" : "earth"; }
    private BuildDevelopedFactoryCommand build(String app, int size, String id) { return new BuildDevelopedFactoryCommand("owner", site(app), app, 1, size, id); }
    private GameState withoutTools(GameState state) {
        return state.withCommercialHubs(state.commercialHubs().stream().map(hub -> {
            var orders = new HashMap<>(hub.activeOrders());
            orders.keySet().removeIf(this::isMetalworkingMaterial);
            return hub.withInventory(0, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders);
        }).toList());
    }
    private GameState world() throws Exception {
        var known = new ArrayList<String>();
        for (var foundation : DataModelLoader.loadTechnologies()) { known.add(foundation.id()); foundation.applications().forEach(app -> known.add(app.id())); }
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var planets = List.of(new Planet("earth", "Earth", "", 6e24, 9.81, SolarRadiation.AU_KM, 0, 12742,
                        "terrestrial", "breathable", true, .3, List.of(), List.of(), List.of()),
                new Planet("micro", "Microgravity site", "", 1e10, .1, SolarRadiation.AU_KM, 0, 10000,
                        "terrestrial", "breathable", true, .3, List.of(), List.of(), List.of()));
        var orders = new HashMap<String, MarketOrder>();
        for (var material : DataModelLoader.loadMaterials()) if (material.equipment() == null
                || "metalworking".equals(material.equipment().type()))
            orders.put(material.id(), new MarketOrder(material.id(), material.equipment() == null ? 1e8 : 1e10, 0, 1, 0));
        var hubs = List.of(new CommercialHub("earth-hub", "earth", 0, 1e12, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders),
                new CommercialHub("micro-hub", "micro", 0, 1e12, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders));
        return GameState.builder().empires(List.of(owner)).commercialHubs(hubs)
                .solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", planets, List.of()))).build();
    }
}
