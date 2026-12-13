package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ApplicationUnlockLifecycleTest {
    @TempDir Path directory;
    private GameState world() {
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100000, 0,
                List.of("sol"), List.of(), Map.of(), List.of("electricity", "industrial_production", "rocketry", "space_stations"), List.of());
        var bill = new HashMap<>(DevelopmentKnowledge.definition("solar_power").generation(1).size(1).materialsKg());
        bill.put("metalworking_tools_l0", 1000.0);
        var orders = new HashMap<String, MarketOrder>(); bill.forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg * 10, 0, 2, 0)));
        return ResearchTestWorld.staffed(GameState.builder().empires(List.of(empire))
                .commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e8,
                        orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders))).build());
    }
    @Test void paidResearchUnlocksMaterialFundedConstructionGenerationAndDiskReload() throws Exception {
        var state = world(); var build = new BuildFacilityCommand("owner", "research-world", "solar_power", "technician", 1);
        assertFalse(build.validate(state)); assertSame(state, build.apply(state));
        var queue = new CommandQueue(); queue.submit(new StartResearchCommand("owner", "solar_power", true, 30));
        state = queue.drainAndExecute(state); assertEquals(0, state.researchProjects().getFirst().accumulatedPoints());
        var processor = new ResearchProcessor(new Random() { @Override public double nextDouble() { return .01; } });
        for (int tick = 0; tick < 20 && !state.researchProjects().isEmpty(); tick++) {
            var result = new ResearchTickProcessor().process(state, List.of(), processor);
            state = state.toBuilder().empires(result.empires()).researchProjects(result.projects())
                    .applicationOptimizations(result.optimizations()).developmentKnowledge(result.knowledge()).build();
        }
        assertTrue(state.researchProjects().isEmpty()); assertTrue(state.empires().getFirst().unlockedTechIds().contains("solar_power"));
        queue.submit(new ResolveApplicationResearchCommand("owner", "solar_power", true)); state = queue.drainAndExecute(state);
        assertTrue(build.validate(state));
        var owner = state.empires().getFirst();
        var outsideOwner = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                owner.treasuryCredits(), owner.corporateTaxRate(), List.of(), owner.ministries(),
                owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds());
        var foreign = new Empire("foreign", "Foreign", "human", "Individualist", 1e6, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var unlicensed = state.toBuilder().empires(List.of(outsideOwner, foreign)).build();
        assertFalse(build.validate(unlicensed));
        var license = new DiplomaticProposal("construction-license", DiplomaticParticipant.empire(owner.id()),
                DiplomaticParticipant.empire(foreign.id()), DiplomaticPact.CONSTRUCTION_LICENSE, 100,
                DiplomaticProposal.STATUS_ACCEPTED);
        var licensed = unlicensed.toBuilder().diplomaticProposals(List.of(license)).build();
        assertTrue(build.validate(licensed));
        queue.submit(build); state = queue.drainAndExecute(state);
        var project = state.expansionProjects().getFirst(); assertFalse(project.requiredMaterialsKg().isEmpty());
        var blocked = new IndustryProcessor().processIndustrialProduction(state.withCommercialHubs(List.of()));
        assertEquals(0, blocked.expansionProjects().getFirst().accumulatedWorkHours());
        var orders = new HashMap<String, MarketOrder>();
        project.requiredMaterialsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 2, 0)));
        state = state.withCommercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 100000, 1000000, 10, orders)));
        double cash = state.empires().getFirst().treasuryCredits();
        for (int tick = 0; tick < 20 && !state.expansionProjects().isEmpty(); tick++) state = new IndustryProcessor().processIndustrialProduction(state);
        assertTrue(state.expansionProjects().isEmpty()); assertTrue(state.empires().getFirst().treasuryCredits() < cash);
        assertTrue(state.commercialHubs().getFirst().activeOrders().values().stream().allMatch(order -> order.supplyKg() < .000001));
        String facility = state.industrialFacilities().getFirst().id();
        var generation = new PowerGenerationProcessor().process(state, Map.of(facility, 100), Map.of());
        assertTrue(generation.generationKw().get("research-world") > 0);
        var file = directory.resolve("application-unlock.scsave").toFile(); var saves = new SaveGameManager(directory);
        saves.save(file, state, 1, "2026-10-13T00:00:00"); var loaded = saves.load(file).toGameState(state.turn(), "RUNNING");
        assertEquals(state.industrialFacilities(), loaded.industrialFacilities());
        assertEquals(state.applicationOptimizations(), loaded.applicationOptimizations());
        assertEquals(generation.generationKw(), new PowerGenerationProcessor().process(loaded, Map.of(facility, 100), Map.of()).generationKw());
    }
    @Test void recipesAndConstructionCannotSkipApplicationsOrInstallFutureWeaponsAsFactories() {
        var state = world(); var empire = state.empires().getFirst();
        assertTrue(ProductionWork.definition("artisanal_capture_fisheries").populationInitiated());
        assertFalse(new BuildFacilityCommand("owner", "research-world", "artisanal_capture_fisheries",
                "farmer", 1).validate(state), "Population-led artisan activity is not a commissioned facility");
        assertTrue(new BuildFacilityCommand("owner", "research-world", com.spaceconquest.engine.ship.ShipyardWorkCapacity.SURFACE_SHIPYARD_APPLICATION_ID,
                "industrial_worker", 1).validate(state));
        assertFalse(IndustryRecipeCatalog.isUnlocked(IndustryRecipeCatalog.find("water_electrolysis"), empire));
        assertFalse(new BuildFacilityCommand("owner", "research-world", "plasma_weapons", "technician", 1).validate(state));
        assertFalse(new BuildFacilityCommand("owner", "research-world", "unknown_application", "technician", 1).validate(state));
        assertFalse(new PlaceFacilityOnTileCommand("research-world", 0, "solar_power", "owner", IndustrialFacility.PUBLIC_STATE, 100, "technician").validate(state));
        var oldPlant = state.withIndustrialFacilities(List.of(new IndustrialFacility("old", "research-world", "solar_power", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0)));
        assertEquals(0, new PowerGenerationProcessor().process(oldPlant, Map.of("old", 100), Map.of()).generationKw().get("research-world"));
        state = state.withIndustrialFacilities(List.of(new IndustrialFacility("existing", "research-world", "smelter", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0)));
        assertFalse(new SetFacilityRecipeCommand("existing", "water_electrolysis").validate(state));
        assertFalse(new SetFacilityRecipeCommand("existing", "unknown_application").validate(state));
    }

    @Test void existingFacilityCannotBeSwitchedToPopulationInitiatedArtisanWork() {
        var state = world();
        var original = state.empires().getFirst();
        var unlocked = new HashSet<>(original.unlockedTechIds());
        unlocked.add("artisanal_capture_fisheries");
        var owner = new Empire(original.id(), original.name(), original.raceId(), original.societyStructure(),
                original.treasuryCredits(), original.corporateTaxRate(), original.controlledSystemIds(),
                original.ministries(), original.systemGovernorAssignments(), List.copyOf(unlocked),
                original.activeShipDesignIds());
        var application = "artisanal_capture_fisheries";
        var equipment = ProductionWork.initialEquipment(application);
        var facility = new IndustrialFacility("legacy-artisan", "research-world", application, owner.id(),
                IndustrialFacility.PUBLIC_STATE, 1, 100, equipment.operatorProfession(), false, 0, equipment);
        state = state.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(facility)).build();

        assertTrue(ProductionWork.supports(facility, application));
        assertFalse(new SetFacilityRecipeCommand(facility.id(), application).validate(state));
        assertFalse(new PlaceFacilityOnTileCommand("research-world", 0, application, owner.id(),
                IndustrialFacility.PUBLIC_STATE, 10, equipment.operatorProfession()).validate(state));
    }

    @Test void massDriverConstructionUsesItsUnlockApplicationRatherThanItsFacilityType() throws Exception {
        var state = world();
        var service = com.spaceconquest.engine.logistics.InfrastructureService.find("mass_driver");
        var build = new BuildFacilityCommand("research-world", "mass_driver", "owner",
                IndustrialFacility.PUBLIC_STATE, service.capability().workers(), service.capability().professionId());
        assertFalse(build.validate(state));

        var technology = DataModelLoader.loadTechnologies().stream()
                .filter(candidate -> candidate.applications().stream()
                        .anyMatch(application -> application.id().equals(service.applicationId())))
                .findFirst().orElseThrow();
        var application = technology.applications().stream()
                .filter(candidate -> candidate.id().equals(service.applicationId())).findFirst().orElseThrow();
        var unlocked = new HashSet<>(state.empires().getFirst().unlockedTechIds());
        unlocked.add(technology.id());
        unlocked.addAll(technology.requiredTechnologies());
        unlocked.add(application.id());
        unlocked.addAll(application.requiredTechnologies());
        var original = state.empires().getFirst();
        var researched = new Empire(original.id(), original.name(), original.raceId(), original.societyStructure(),
                original.treasuryCredits(), original.corporateTaxRate(), original.controlledSystemIds(),
                original.ministries(), original.systemGovernorAssignments(), List.copyOf(unlocked),
                original.activeShipDesignIds());
        state = state.toBuilder().empires(List.of(researched)).build();
        assertTrue(build.validate(state));
    }
}
