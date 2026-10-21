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

    @Test void everyProductionApplicationDeclaresMachineryAndAllTenSizes() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        DevelopmentCatalogValidation.validate(catalog, DataModelLoader.loadMaterials());
        for (var foundation : catalog) for (var app : foundation.applications()) {
            if (app.productionRecipe() == null) continue;
            assertNotNull(app.development(), app.id());
            for (var generation : app.development().generations()) {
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

    @Test void migratedFactoriesQuoteCapacityPowerAndPhysicalBillsAtEverySize() throws Exception {
        var state = world();
        for (String app : MIGRATED) {
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            ProductionWork.Quote baseline = null;
            for (int size = 1; size <= 10; size++) {
                var quote = build(app, size, null).quote(state); double scale = FactorySizing.multiplier(size);
                assertTrue(quote.valid(), app + ": " + quote.blocker());
                assertEquals((generation.recipe().extractsDeposit() ? 200 : 100) * scale,
                        quote.materialsKg().get("metalworking_tools_l0"), 1e-7);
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

    @Test void constructionAndExpansionRetainPaidMachineryAcrossReload() throws Exception {
        var state = world();
        for (String app : MIGRATED) { var command = build(app, 1, null); assertTrue(command.validate(state), app); state = command.apply(state); }
        state = complete(state);
        for (var facility : state.industrialFacilities()) {
            var command = build(facility.applicationId(), 2, facility.id()); var quote = command.quote(state);
            assertTrue(quote.valid(), quote.blocker());
            var base = DevelopmentKnowledge.definition(facility.applicationId()).generation(1).size(1);
            assertEquals(base.equipment().getFirst().quantityKg() / 2, quote.materialsKg().get("metalworking_tools_l0"), 1e-8);
            assertEquals(base.expansionWork() / 2, quote.work(), 1e-8); state = command.apply(state);
        }
        state = complete(state);
        double installed = 0;
        for (var facility : state.industrialFacilities()) {
            var installation = DevelopedFactory.installation(facility); assertEquals(2, installation.size());
            assertEquals(1, installation.sophistication());
            double kg = installation.machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum();
            assertEquals((IndustryRecipeCatalog.find(facility.applicationId()).extractsDeposit() ? 200 : 100) * 1.5, kg, 1e-8);
            installed += kg;
        }
        assertEquals(installed, 2e8 - state.commercialHubs().stream()
                .mapToDouble(hub -> hub.activeOrders().get("metalworking_tools_l0").supplyKg()).sum(), 1e-7);
        var manager = new SaveGameManager(directory); var file = manager.save("factory-development", state, 1, GameClock.START_TIME.toString());
        var restored = manager.load(file.toFile()).toGameState(state.turn(), state.status());
        assertEquals(state.industrialFacilities(), restored.industrialFacilities());
        assertEquals(state.commercialHubs(), restored.commercialHubs());
    }

    private GameState complete(GameState state) {
        for (int day = 0; day < 30 && !state.expansionProjects().isEmpty(); day++) state = new IndustryProcessor().processIndustrialProduction(state);
        assertTrue(state.expansionProjects().isEmpty()); return state;
    }
    private String site(String app) { return "zero_g_platinum".equals(app) ? "micro" : "earth"; }
    private BuildDevelopedFactoryCommand build(String app, int size, String id) { return new BuildDevelopedFactoryCommand("owner", site(app), app, 1, size, id); }
    private GameState withoutTools(GameState state) {
        return state.withCommercialHubs(state.commercialHubs().stream().map(hub -> {
            var orders = new HashMap<>(hub.activeOrders()); orders.remove("metalworking_tools_l0");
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
        for (var material : DataModelLoader.loadMaterials()) if (material.equipment() == null || material.id().equals("metalworking_tools_l0"))
            orders.put(material.id(), new MarketOrder(material.id(), 1e8, 0, 1, 0));
        var hubs = List.of(new CommercialHub("earth-hub", "earth", 0, 1e12, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders),
                new CommercialHub("micro-hub", "micro", 0, 1e12, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders));
        return GameState.builder().empires(List.of(owner)).commercialHubs(hubs)
                .solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", planets, List.of()))).build();
    }
}
