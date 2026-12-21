package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.technology.DevelopmentDefinition;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FactoryConstructionTest {
    @TempDir Path directory;
    private record Paid(GameState state, HouseholdEconomyProcessor.TurnResult payroll) {}

    @Test void constructionCrewEquipmentUsesTheSharedHubPurchaseQueue() throws Exception {
        var state = world();
        var purchases = MarketPurchaseQueue.openFor(state);

        var prepared = FactoryConstruction.prepare(state, purchases);
        var settlement = purchases.finish();

        assertFalse(settlement.receipts().isEmpty());
        assertTrue(settlement.receipts().stream().allMatch(receipt -> receipt.hubId().equals("hub")));
        assertFalse(prepared.businessLedger().constructionTeams().isEmpty());
        assertTrue(prepared.commercialHubs().getFirst().activeOrders().values().stream()
                .anyMatch(order -> order.supplyKg() < state.commercialHubs().getFirst()
                        .activeOrders().get(order.resourceId()).supplyKg()));
    }

    @Test void twoProjectsShareOnePaidCrewAndReusableEquipmentInsteadOfDoublingConstruction() throws Exception {
        var state = world(); var paid = payroll(state);
        var team = paid.state().businessLedger().constructionTeams().values().iterator().next();
        var capability = DevelopmentKnowledge.definition("alloy_steel").generation(1).construction();
        int workers = paid.payroll().paidWorkersByFacility().get(team.id());
        assertTrue(workers > 0 && workers <= capability.equipment().referenceOperators());
        assertTrue(paid.payroll().wagesByFacility().get(team.id()) > 0);
        assertEquals(capability.equipmentMaterialsKg(), team.equipmentKg());
        assertEquals(1, paid.state().businessLedger().constructionTeams().size());
        var unchanged = FactoryConstruction.prepare(paid.state());
        assertEquals(paid.state().commercialHubs(), unchanged.commercialHubs());
        assertEquals(paid.state().empires(), unchanged.empires());
        var result = new IndustryProcessor().processIndustrialProduction(paid.state(), paid.payroll().paidWorkersByFacility());
        double sharedWorkPerProject = capability.equipment().ratedWorkPerDay()
                * Math.min(1, workers / (double) (capability.equipment().referenceOperators() * 2));
        assertEquals(sharedWorkPerProject, result.expansionProjects().get(0).accumulatedWorkHours(), 1e-6);
        assertEquals(sharedWorkPerProject, result.expansionProjects().get(1).accumulatedWorkHours(), 1e-6);
        var single = payroll(state.toBuilder().expansionProjects(List.of(state.expansionProjects().getFirst())).build());
        var alone = new IndustryProcessor().processIndustrialProduction(single.state(), single.payroll().paidWorkersByFacility());
        int singleWorkers = single.payroll().paidWorkersByFacility().get(team.id());
        double singleWork = capability.equipment().ratedWorkPerDay()
                * Math.min(1, singleWorkers / (double) capability.equipment().referenceOperators());
        assertEquals(singleWork, alone.expansionProjects().getFirst().accumulatedWorkHours(), 1e-6);
        assertTrue(singleWork > sharedWorkPerProject);
        assertEquals(result.expansionProjects(), new IndustryProcessor().processIndustrialProduction(result,
                paid.payroll().paidWorkersByFacility()).expansionProjects(), "A paid crew cannot work twice on the same tick");
        assertTrue(result.industrialFacilities().stream().allMatch(f -> f.tier() == 0));
    }

    @Test void unpaidCrewsAndMissingLocalEquipmentDoNotAdvanceProjects() throws Exception {
        var prepared = FactoryConstruction.prepare(world()); var owner = prepared.empires().getFirst();
        var poor = prepared.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 0,
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(),
                owner.unlockedTechIds(), owner.activeShipDesignIds())));
        var unpaid = payroll(poor);
        var noLabor = new IndustryProcessor().processIndustrialProduction(unpaid.state(), unpaid.payroll().paidWorkersByFacility());
        assertTrue(noLabor.expansionProjects().stream().allMatch(p -> p.accumulatedWorkHours() == 0));
        assertTrue(noLabor.businessLedger().constructionTeams().values().stream().allMatch(t -> t.paidWorkers() == 0));
        var state = world(); var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        double unavailableKg = 0;
        for (String toolId : MaterialGradePolicy.qualifyingMaterialIds("metalworking_tools_l0", MaterialGradePolicy.catalog())) {
            var removed = orders.remove(toolId);
            if (removed != null) unavailableKg += removed.supplyKg();
        }
        var missing = state.withCommercialHubs(List.of(hub.withInventory(state.turn(), hub.currentStoredWeightKg() - unavailableKg, orders),
                new CommercialHub("remote", "another-body", 0, 1e6, 10000, 10, Map.of("metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 10000, 0, 1, 0)))));
        var unequipped = payroll(missing);
        var noEquipment = new IndustryProcessor().processIndustrialProduction(unequipped.state(), unequipped.payroll().paidWorkersByFacility());
        assertTrue(noEquipment.expansionProjects().stream().allMatch(p -> p.accumulatedWorkHours() == 0));
        assertTrue(noEquipment.businessLedger().constructionTeams().values().stream().allMatch(t -> t.equipmentKg().isEmpty()));
        assertTrue(FactoryConstruction.payrollJobs(unequipped.state()).isEmpty());
        assertTrue(new IndustryProcessor().processIndustrialProduction(prepared).expansionProjects().stream()
                .allMatch(p -> p.accumulatedWorkHours() == 0), "Missing payroll is not free construction");
    }

    @Test void savedConstructionTeamsRetainTheirAssetsAndReceiptsAndResumeOnTheNextDay() throws Exception {
        var paid = payroll(world());
        var first = new IndustryProcessor().processIndustrialProduction(paid.state(), paid.payroll().paidWorkersByFacility());
        var saves = new SaveGameManager(directory); var path = saves.save("construction-teams", first, 1, GameClock.START_TIME.toString());
        var loaded = saves.load(path.toFile()).toGameState(first.turn(), first.status());
        assertEquals(first.businessLedger().constructionTeams(), loaded.businessLedger().constructionTeams());
        assertEquals(first.expansionProjects(), loaded.expansionProjects());
        var next = payroll(loaded.withTurn(1));
        var second = new IndustryProcessor().processIndustrialProduction(next.state(), next.payroll().paidWorkersByFacility());
        for (int i = 0; i < first.expansionProjects().size(); i++)
            assertTrue(second.expansionProjects().get(i).accumulatedWorkHours()
                    > first.expansionProjects().get(i).accumulatedWorkHours());
        var closed = BusinessSettlement.closeDay(second).state();
        assertEquals(second.businessLedger().constructionTeams(), closed.businessLedger().constructionTeams());
        assertThrows(UnsupportedOperationException.class, () -> second.businessLedger().constructionTeams().clear());
    }

    @Test void currentApplicationGenerationsDeclareConstructionAndBootstrapNeedsNoUnavailableTools() throws Exception {
        int count = 0, bootstrap = 0;
        for (var technology : DataModelLoader.loadTechnologies()) for (var app : technology.applications()) {
            if (app.development() == null) continue;
            for (var generation : app.development().generations()) if (generation.facility()) {
                count++; var cap = generation.construction(); assertNotNull(cap, app.id());
                assertTrue(cap.equipment().referenceOperators() > 0); assertTrue(cap.equipment().ratedWorkPerDay() > 0);
                if (generation.level() == 0) { bootstrap++; assertTrue(cap.equipmentMaterialsKg().isEmpty()); }
                else assertFalse(cap.equipmentMaterialsKg().isEmpty(), app.id());
            }
        }
        assertTrue(count >= 403); assertEquals(1, bootstrap);
    }

    @Test void addingALinePaysItsFullGenerationBillWhileUpgradingReusesInstalledStructure() throws Exception {
        var state = world(); var known = new HashMap<String, Integer>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            known.put(technology.id(), 10);
            technology.applications().forEach(application -> known.put(application.id(), 10));
        }
        state = state.toBuilder().developmentKnowledge(new com.spaceconquest.engine.technology.DevelopmentKnowledge(
                Map.of("owner", known))).build();
        String application = "electronics";
        var firstLine = DevelopedFactory.quote(state, "owner", "site", application, 1, 1, null);
        assertTrue(firstLine.valid(), firstLine.blocker());
        var existing = new IndustrialFacility("electronics-line-1", "site", application, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0, firstLine.equipment());
        state = state.withIndustrialFacilities(List.of(existing));

        var upgrade = DevelopedFactory.quote(state, "owner", "site", application, 2, 1, existing);
        var separateLine = DevelopedFactory.quote(state, "owner", "site", application, 2, 1, null);

        assertTrue(upgrade.valid(), upgrade.blocker());
        assertTrue(separateLine.valid(), separateLine.blocker());
        assertTrue(upgrade.work() < separateLine.work(), "refitting a line should require less work than constructing it anew");
        assertTrue(upgrade.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                < separateLine.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                "a same-size generation upgrade reuses matching installed structure");
        var targetSize = DevelopmentKnowledge.definition(application).generation(2).size(1);
        assertEquals(targetSize.constructionWork(), separateLine.work(), 1e-7,
                "a new production line pays the complete declared construction work");
        double targetBillMass = targetSize.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + targetSize.equipment().stream().mapToDouble(DevelopmentDefinition.EquipmentNeed::quantityKg).sum();
        double upgradeBillMass = upgrade.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(targetSize.constructionWork() * upgradeBillMass / targetBillMass, upgrade.work(), 1e-7,
                "generation upgrade work follows its share of the target construction bill");
        var levelTwoTools = DevelopmentKnowledge.definition(application).generation(2).size(1).equipment().getFirst();
        assertTrue(upgrade.equipment().installation().machinery().stream().anyMatch(machine ->
                machine.type().equals(levelTwoTools.type()) && machine.level() >= levelTwoTools.minimumLevel()));
        var upgradedFacility = new IndustrialFacility("electronics-line-upgraded", "site", application, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0, upgrade.equipment());
        var installation = upgrade.equipment().installation();
        var expectedMaintenance = new HashMap<>(ConstructionMaterialMaintenance.dailyStructuralReplacementRequirements(
                installation.embodiedMaterialsKg()));
        var installedEquipment = new HashMap<String, Double>();
        installation.machinery().forEach(machine -> installedEquipment.merge(machine.materialId(), machine.kg(), Double::sum));
        ConstructionMaterialMaintenance.dailyEquipmentReplacementRequirements(installedEquipment)
                .forEach((material, kg) -> expectedMaintenance.merge(material, kg, Double::sum));
        assertEquals(expectedMaintenance,
                FacilityMaintenancePolicy.dailyMaterialRequirements(state, upgradedFacility),
                "the upgraded line's maintenance follows its own installed material and machinery bill");
    }

    @Test void paidConstructionCrewPersistsForTheNextTickWithoutAnIndustryAccount() throws Exception {
        var paid = payroll(world());
        var team = paid.state().businessLedger().constructionTeams().values().iterator().next();
        assertTrue(paid.payroll().paidWorkersByFacility().getOrDefault(team.id(), 0) > 0);
        assertTrue(team.paidWorkers() > 0, "construction payroll must survive the household settlement handoff");

        var next = new IndustryProcessor().processIndustrialProduction(paid.state().withTurn(1), Map.of());

        assertTrue(next.expansionProjects().stream().mapToDouble(FacilityExpansionProject::accumulatedWorkHours)
                .sum() > 0, "the previous day's paid crew should work without a factory-account payroll entry");
    }

    @Test void corporateConstructionPaysItsOwnCrewAndExpansionDoesNotReuseProductionLabor() throws Exception {
        var state = world(); var first = state.industrialFacilities().getFirst();
        var currentGear = state.expansionProjects().getFirst().targetEquipment();
        var facilities = new ArrayList<IndustrialFacility>();
        facilities.add(new IndustrialFacility(first.id(), first.planetId(), first.applicationId(), "builder", IndustrialFacility.PRIVATE_CORPORATE,
                1, 10, "industrial_worker", false, 0, currentGear));
        var other = state.industrialFacilities().getLast();
        facilities.add(new IndustrialFacility(other.id(), other.planetId(), other.applicationId(), "builder", IndustrialFacility.PRIVATE_CORPORATE,
                0, 0, "industrial_worker", false, 0));
        state = state.toBuilder().industrialFacilities(facilities).corporations(List.of(new Corporation("builder", "Builder", "owner", "site",
                "INDUSTRY", 1_000_000, List.of(first.id(), other.id()), List.of(), List.of())))
                .expansionProjects(List.of(state.expansionProjects().getLast())).build();
        var expansion = DevelopedFactory.quote(state, "builder", "site", first.applicationId(), 1, 2, facilities.getFirst());
        assertTrue(expansion.valid(), expansion.blocker());
        state = state.toBuilder().expansionProjects(List.of(new FacilityExpansionProject("build-a-project", first.id(), 1, 0, expansion.work(), 0,
                expansion.materialsKg(), Map.of(), expansion.equipment()), state.expansionProjects().getLast())).build();
        var paid = payroll(state); var team = paid.state().businessLedger().constructionTeams().values().iterator().next();
        assertEquals(10, paid.payroll().paidWorkersByFacility().getOrDefault(first.id(), 0));
        assertTrue(paid.payroll().paidWorkersByFacility().getOrDefault(team.id(), 0) > 0);
        assertTrue(paid.state().corporations().getFirst().liquidCapitalReserves() >= 0);
        assertTrue(paid.state().corporations().getFirst().liquidCapitalReserves() < 1_000_000);
        var result = new IndustryProcessor().processIndustrialProduction(paid.state(), paid.payroll().paidWorkersByFacility());
        assertTrue(result.expansionProjects().stream().mapToDouble(FacilityExpansionProject::accumulatedWorkHours).sum() > 0);
        assertEquals(1, DevelopedFactory.installation(result.industrialFacilities().getFirst()).size(), "Incomplete expansion keeps the original equipment");
    }

    @Test void factoryQuoteHonorsAnAcceptedConstructionLicenseForTheCorporateOwner() throws Exception {
        var state = world();
        var parent = state.empires().getFirst();
        var foreign = new Empire("foreign", "Foreign", "human", "Individualist", 1e8, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var home = new Empire(parent.id(), parent.name(), parent.raceId(), parent.societyStructure(),
                parent.treasuryCredits(), parent.corporateTaxRate(), List.of("home"), parent.ministries(),
                parent.systemGovernorAssignments(), parent.unlockedTechIds(), parent.activeShipDesignIds());
        var sender = com.spaceconquest.engine.governance.DiplomaticParticipant.empire(home.id());
        var receiver = com.spaceconquest.engine.governance.DiplomaticParticipant.empire(foreign.id());
        var license = new com.spaceconquest.engine.governance.DiplomaticProposal("license", sender, receiver,
                com.spaceconquest.engine.governance.DiplomaticPact.CONSTRUCTION_LICENSE, 100,
                com.spaceconquest.engine.governance.DiplomaticProposal.STATUS_ACCEPTED);
        var builder = new Corporation("builder", "Builder", home.id(), "site", "INDUSTRY", 1e6,
                List.of(), List.of(), List.of());
        var foreignSite = state.toBuilder().empires(List.of(home, foreign)).corporations(List.of(builder)).build();

        assertEquals(DevelopedFactory.BlockerCode.SITE_NOT_CONTROLLED,
                DevelopedFactory.quote(foreignSite, builder.id(), "site", "alloy_steel", 1, 1, null)
                        .blockerData().code());
        var licensedSite = foreignSite.toBuilder().diplomaticProposals(List.of(license)).build();
        assertEquals(List.of("home"), licensedSite.empires().getFirst().controlledSystemIds());
        assertEquals(List.of("sol"), licensedSite.empires().getLast().controlledSystemIds());
        assertEquals(sender, licensedSite.diplomaticProposals().getFirst().sender());
        assertEquals(receiver, licensedSite.diplomaticProposals().getFirst().receiver());
        assertTrue(com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(licensedSite, builder.id(), "sol"));
        var quote = DevelopedFactory.quote(licensedSite, builder.id(), "site", "alloy_steel", 1, 1, null);
        assertTrue(quote.valid(), quote.blocker());
    }

    @Test void hiveConstructionUsesPhysicalSpareWorkersAndCannotDoubleBookProductionJobs() throws Exception {
        var base = world(); var owner = base.empires().getFirst();
        var hive = new Empire(owner.id(), owner.name(), owner.raceId(), "Hive mind", 0, owner.corporateTaxRate(), owner.controlledSystemIds(),
                owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds());
        var facilities = base.industrialFacilities().stream().map(f -> new IndustrialFacility(f.id(), f.planetId(), f.applicationId(), f.ownerEntityId(),
                IndustrialFacility.HIVE_GRID, 0, 0, f.workerProfessionId(), false, 0)).toList();
        var state = FactoryConstruction.prepare(base.withEmpires(List.of(hive)).withIndustrialFacilities(facilities));
        var result = new IndustryProcessor().processIndustrialProduction(state, Map.of());
        assertEquals(0, result.empires().getFirst().treasuryCredits());
        var capability = DevelopmentKnowledge.definition("alloy_steel").generation(1).construction();
        double sharedHiveWork = capability.equipment().ratedWorkPerDay() / 2;
        assertEquals(sharedHiveWork, result.expansionProjects().get(0).accumulatedWorkHours(), 1e-6);
        assertEquals(sharedHiveWork, result.expansionProjects().get(1).accumulatedWorkHours(), 1e-6);
        var fullyAssigned = state.withIndustrialFacilities(facilities.stream().map(f -> new IndustrialFacility(f.id(), f.planetId(), f.applicationId(),
                f.ownerEntityId(), f.ownershipType(), 1, 1000, f.workerProfessionId(), false, 0)).toList());
        var blocked = new IndustryProcessor().processIndustrialProduction(fullyAssigned, Map.of());
        assertTrue(blocked.expansionProjects().stream().allMatch(p -> p.accumulatedWorkHours() == 0));
        assertTrue(blocked.businessLedger().constructionTeams().values().stream().allMatch(t -> t.paidWorkers() == 0));
    }

    private GameState world() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays");
        var orders = new HashMap<String, MarketOrder>();
        for (var material : DataModelLoader.loadMaterials()) orders.put(material.id(), new MarketOrder(material.id(),
                material.equipment() == null ? 10000 : 100_000_000, 100, 1, 0));
        state = state.toBuilder().industrialFacilities(List.of()).corporations(List.of())
                .commercialHubs(List.of(new CommercialHub("hub", "site", 0, 1e9,
                        orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders)))
                .industryAccounts(List.of()).build();
        var quote = DevelopedFactory.quote(state, "owner", "site", "alloy_steel", 1, 1, null);
        assertTrue(quote.valid(), quote.blocker());
        var facilities = new ArrayList<IndustrialFacility>(); var projects = new ArrayList<FacilityExpansionProject>();
        for (String id : List.of("build-a", "build-b")) {
            facilities.add(new IndustrialFacility(id, "site", "alloy_steel", "owner", IndustrialFacility.PUBLIC_STATE, 0, 0, "industrial_worker", false, 0));
            projects.add(new FacilityExpansionProject(id + "-project", id, 1, 0, quote.work(), 0, quote.materialsKg(), Map.of(), quote.equipment()));
        }
        return state.toBuilder().industrialFacilities(facilities).expansionProjects(projects).build();
    }
    private Paid payroll(GameState state) {
        var result = new HouseholdEconomyProcessor().process(state, List.of());
        return new Paid(state.toBuilder().empires(result.empires()).corporations(result.corporations()).commercialHubs(result.commercialHubs())
                .industryAccounts(result.industryAccounts()).marketAccounts(result.marketAccounts()).householdAccounts(result.householdAccounts())
                .businessLedger(result.businessLedger()).build(), result);
    }
}
