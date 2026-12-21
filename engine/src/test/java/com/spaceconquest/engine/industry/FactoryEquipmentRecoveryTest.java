package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FactoryEquipmentRecoveryTest {
    private record UpgradeFixture(GameState state, IndustrialFacility facility, DevelopedFactory.Quote quote) {}
    @TempDir Path saveDirectory;

    @Test void completedEquipmentRecoveryUsesLocalScrapMarketAndSettlesOnlyOnce() {
        assertEquals(Map.of("steel_scrap", 1.0), EquipmentRecoveryCatalog.outputsKgPerInputKg("metalworking_tools_l0"));
        var state = world(100_000);
        var result = new IndustryProcessor().processIndustrialProduction(state);
        var facility = result.industrialFacilities().getFirst();
        var installation = facility.productionEquipment().installation();
        assertTrue(installation.retiredMachinery().isEmpty());
        assertEquals(100, result.commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());
        assertEquals(100, result.commercialHubs().getFirst().currentStoredWeightKg());
        assertTrue(result.empires().getFirst().treasuryCredits() > 0);
        var second = FactoryEquipmentRecovery.settleRetiredMachinery(result);
        assertEquals(100, second.commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());
        assertEquals(Map.of("steel", 25.0), DevelopedFactory.installation(result.industrialFacilities().getFirst()).embodiedMaterialsKg());
        assertEquals(Map.of("steel", 0.08), DevelopedFactory.installation(result.industrialFacilities().getFirst())
                .constructionRecoveryResidualKgPerInputKg());
    }

    @Test void recoveryProfilesAccountForMarketableProductsAndDisposedResidue() {
        var profile = new com.spaceconquest.engine.technology.EquipmentRecoveryProfile(Map.of("steel_scrap", 0.8), 0.2);
        assertEquals(1, profile.outputsKgPerInputKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + profile.residualKgPerInputKg(), 1e-12);
        assertThrows(IllegalArgumentException.class,
                () -> new com.spaceconquest.engine.technology.EquipmentRecoveryProfile(Map.of("steel_scrap", 0.8), 0.1));
        assertDoesNotThrow(() -> new com.spaceconquest.engine.technology.EquipmentRecoveryProfile(Map.of(), 1));
    }

    @Test void equipmentStaysInstalledWhenLocalBuyerCannotFundRecoveryAndCanSettleLater() {
        var state = world(0);
        var blocked = FactoryEquipmentRecovery.settleRetiredMachinery(state);
        assertEquals(1, blocked.industrialFacilities().getFirst().productionEquipment().installation().retiredMachinery().size());
        assertEquals(0, blocked.commercialHubs().getFirst().currentStoredWeightKg());
        var funded = blocked.withMarketAccounts(List.of(new MarketAccount("hub", 100_000)));
        var recovered = FactoryEquipmentRecovery.settleRetiredMachinery(funded);
        assertTrue(recovered.industrialFacilities().getFirst().productionEquipment().installation().retiredMachinery().isEmpty());
        assertEquals(100, recovered.commercialHubs().getFirst().currentStoredWeightKg());
    }

    @Test void completedSophisticationUpgradeRecoversReplacedToolsOnlyAfterCompletion() throws Exception {
        var fixture = upgradeFixture();
        var target = fixture.quote().equipment();
        var project = new FacilityExpansionProject("upgrade", fixture.facility().id(), 1,
                fixture.quote().work(), fixture.quote().work(), 0, fixture.quote().materialsKg(),
                fixture.quote().materialsKg(), target, fixture.quote().materialsKg());
        var pending = fixture.state().withExpansionProjects(List.of(project));

        assertEquals(1, target.installation().retiredMachinery().size());
        assertEquals(0, fixture.state().commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());
        var completed = new IndustryProcessor().processIndustrialProduction(pending);

        assertEquals(2, DevelopedFactory.installation(completed.industrialFacilities().getFirst()).sophistication());
        var installed = DevelopedFactory.installation(completed.industrialFacilities().getFirst());
        assertTrue(installed.retiredMachinery().isEmpty());
        double higherGradeToolsKg = fixture.quote().equipment().installation().machinery().stream()
                .filter(machine -> machine.materialId().equals("metalworking_tools_l2"))
                .mapToDouble(FactoryInstallation.Machine::kg).sum();
        assertTrue(higherGradeToolsKg > 0);
        assertEquals(higherGradeToolsKg, installed.machinery().stream()
                .filter(machine -> machine.materialId().equals("metalworking_tools_l2"))
                .mapToDouble(FactoryInstallation.Machine::kg).sum(), 1e-6);
        assertEquals(higherGradeToolsKg, installed.installedMaterialSourcesKg().get("metalworking_tools_l2"), 1e-6);
        assertEquals(Map.of(2, higherGradeToolsKg), installed.installedMaterialGradeMassKg().get("metalworking_tools"));
        assertEquals(3_750_000, completed.commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());
        assertEquals(0, completed.commercialHubs().getFirst().activeOrders().get("machinery_scrap").supplyKg());
    }

    @Test void partialOrCancelledSophisticationUpgradeKeepsOldToolsInstalled() throws Exception {
        var fixture = upgradeFixture();
        var project = new FacilityExpansionProject("upgrade", fixture.facility().id(), 1,
                fixture.quote().work() / 2, fixture.quote().work(), 0, fixture.quote().materialsKg(),
                fixture.quote().materialsKg(), fixture.quote().equipment());
        var partial = new IndustryProcessor().processIndustrialProduction(fixture.state().withExpansionProjects(List.of(project)));

        assertEquals(1, DevelopedFactory.installation(partial.industrialFacilities().getFirst()).sophistication());
        assertTrue(DevelopedFactory.installation(partial.industrialFacilities().getFirst()).retiredMachinery().isEmpty());
        assertEquals(0, partial.commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());

        var staged = fixture.state().withExpansionProjects(List.of(project));
        var cancelled = new IndustryProcessor().processIndustrialProduction(staged.withExpansionProjects(List.of()));
        assertEquals(1, DevelopedFactory.installation(cancelled.industrialFacilities().getFirst()).sophistication());
        assertTrue(DevelopedFactory.installation(cancelled.industrialFacilities().getFirst()).retiredMachinery().isEmpty());
        assertEquals(0, cancelled.commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());
    }

    @Test void inProgressUpgradeSourcesSurviveSaveReloadAndAreInstalledOnceOnCompletion() throws Exception {
        var fixture = upgradeFixture();
        var quote = fixture.quote();
        var project = new FacilityExpansionProject("upgrade", fixture.facility().id(), 1,
                quote.work() / 2, quote.work(), 0, quote.materialsKg(), quote.materialsKg(),
                quote.equipment(), quote.materialsKg());
        var partial = new IndustryProcessor().processIndustrialProduction(
                fixture.state().withExpansionProjects(List.of(project)));
        assertEquals(1, partial.expansionProjects().size());
        assertEquals(quote.materialsKg(), partial.expansionProjects().getFirst().consumedMaterialSourcesKg());

        var restored = saveReload(partial);
        var restoredProject = restored.expansionProjects().getFirst();
        assertEquals(project.consumedMaterialSourcesKg(), restoredProject.consumedMaterialSourcesKg());
        assertEquals(quote.equipment().installation(), restoredProject.targetEquipment().installation());
        var completeProject = new FacilityExpansionProject(restoredProject.projectId(), restoredProject.facilityId(),
                restoredProject.targetTier(), quote.work(), quote.work(), restoredProject.costCredits(),
                restoredProject.requiredMaterialsKg(), restoredProject.consumedMaterialsKg(),
                restoredProject.targetEquipment(), restoredProject.consumedMaterialSourcesKg());
        var completed = new IndustryProcessor().processIndustrialProduction(
                restored.withExpansionProjects(List.of(completeProject)));
        var installation = DevelopedFactory.installation(completed.industrialFacilities().getFirst());
        double highGradeToolsKg = quote.equipment().installation().machinery().stream()
                .filter(machine -> machine.materialId().equals("metalworking_tools_l2"))
                .mapToDouble(FactoryInstallation.Machine::kg).sum();
        assertEquals(highGradeToolsKg, installation.installedMaterialSourcesKg().get("metalworking_tools_l2"), 1e-6);
        assertEquals(installation.embodiedMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                installation.constructionMaterialReceipts().stream()
                        .mapToDouble(FactoryConstructionMaterialReceipt::quantityKg).sum(), 0.02);
        var processedAgain = new IndustryProcessor().processIndustrialProduction(completed);
        assertEquals(installation, DevelopedFactory.installation(processedAgain.industrialFacilities().getFirst()));
    }

    @Test void completedFactoryConstructionCapturesHigherGradeElectronicsBoughtFromTheLocalMarket() throws Exception {
        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("hydroponic_growth_arrays");
        var knowledge = DevelopmentKnowledge.empty().learn("owner", "methalox_rocket_engines", 2)
                .learn("owner", "electronics", 2).learn("owner", "electronic_computers", 2);
        state = state.toBuilder().developmentKnowledge(knowledge).build();
        var orders = new HashMap<String, MarketOrder>();
        var materials = DataModelLoader.loadMaterials();
        for (var material : materials)
            orders.put(material.id(), new MarketOrder(material.id(), 100_000_000, 0, 1, 0));
        materials.stream().filter(material -> "electronics".equals(material.gradeFamily())
                && !material.id().equals("electronics_l10"))
                .forEach(material -> orders.put(material.id(), new MarketOrder(material.id(), 0, 0, 1, 0)));
        orders.put("electronics_l10", new MarketOrder("electronics_l10", 100_000, 0, 1, 0));
        orders.put("electronic_computers", new MarketOrder("electronic_computers", 0, 0, 1, 0));
        orders.put("electronic_computers_l10", new MarketOrder("electronic_computers_l10", 100_000, 0, 1, 0));
        var hub = new CommercialHub("hub", "site", 0, 1_000_000_000_000d,
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders);
        state = state.toBuilder().commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 1_000_000_000_000d))).build();
        var quote = DevelopedFactory.quote(state, "owner", "site", "methalox_rocket_engines", 2, 1, null);
        assertTrue(quote.valid(), quote.blocker());
        double electronicsKg = quote.equipment().installation().embodiedMaterialsKg().get("electronics");
        var purchase = ConstructionProgress.advance(state, "site", "owner", quote.materialsKg(), Map.of(), Map.of(),
                0, quote.work(), quote.work());
        assertTrue(purchase.complete());
        assertEquals(electronicsKg, purchase.consumedSourcesKg().getOrDefault("electronics_l10", 0.0), 1e-6,
                purchase.consumedSourcesKg().toString());

        var pendingInstallation = new FactoryInstallation(2, 1, List.of(), List.of());
        var pendingEquipment = quote.equipment().withInstallation(pendingInstallation);
        var facility = new IndustrialFacility("engine-plant", "site", "methalox_rocket_engines", "owner",
                IndustrialFacility.PUBLIC_STATE, 0, 0, pendingEquipment.operatorProfession(), true, 0, pendingEquipment);
        var project = new FacilityExpansionProject("engine-plant-project", facility.id(), 1,
                purchase.workHours(), quote.work(), 0, quote.materialsKg(), purchase.consumedKg(),
                quote.equipment(), purchase.consumedSourcesKg());
        var prepared = purchase.state().withIndustrialFacilities(List.of(facility)).withExpansionProjects(List.of(project));
        var completed = new IndustryProcessor().processIndustrialProduction(prepared);
        var installation = DevelopedFactory.installation(completed.industrialFacilities().getFirst());
        var electronicsReceiptKg = installation.constructionMaterialReceipts().stream()
                .filter(receipt -> receipt.sourceMaterialId().equals("electronics_l10"))
                .mapToDouble(FactoryConstructionMaterialReceipt::quantityKg).sum();
        assertEquals(electronicsKg, electronicsReceiptKg, 1e-6);
        assertEquals(electronicsKg, installation.installedMaterialSourcesKg().get("electronics_l10"), 1e-6);
        assertEquals(Map.of(10, electronicsKg), installation.installedMaterialGradeMassKg().get("electronics"));
    }

    private UpgradeFixture upgradeFixture() throws Exception {
        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("hydroponic_growth_arrays");
        var materials = DataModelLoader.loadMaterials();
        var orders = new HashMap<String, MarketOrder>();
        materials.forEach(material -> orders.put(material.id(), new MarketOrder(material.id(), 0, 0, 1, 0)));
        orders.put("machinery", new MarketOrder("machinery", 1_250_000, 0, 1, 0));
        orders.put("machinery_l2", new MarketOrder("machinery_l2", 2_000_000, 0, 1, 0));
        orders.put("metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 5_000_000, 0, 1, 0));
        orders.put("metalworking_tools_l1", new MarketOrder("metalworking_tools_l1", 0, 0, 1, 0));
        orders.put("metalworking_tools_l2", new MarketOrder("metalworking_tools_l2", 6_000_000, 0, 1, 0));
        orders.put("steel_scrap", new MarketOrder("steel_scrap", 0, 5_000_000, 2, 0));
        var hub = new CommercialHub("hub", "site", 0, 1_000_000_000, 14_250_000, 10, orders);
        var current = state.toBuilder().commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", 1_000_000_000_000d)))
                .developmentKnowledge(DevelopmentKnowledge.empty().learn("owner", "machine_tool_manufacturing", 1)).build();
        var initial = DevelopedFactory.quote(current, "owner", "site", "machine_tool_manufacturing", 1, 1, null);
        assertTrue(initial.valid(), initial.blocker());
        var initialInstallation = initial.equipment().installation();
        var initialReceipts = FactoryConstructionMaterialReceipt.allocate(initialInstallation.embodiedMaterialsKg(),
                initial.materialsKg(), initialInstallation.constructionRecoveryOutputsKgPerInputKg(),
                initialInstallation.constructionRecoveryResidualKgPerInputKg());
        var installedEquipment = initial.equipment().withInstallation(initialInstallation
                .withInstalledMaterialSources(initial.materialsKg()).withConstructionMaterialReceipts(initialReceipts));
        var facility = new IndustrialFacility("tool-factory", "site", "machine_tool_manufacturing", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "industrial_worker", false, 0, installedEquipment);
        var remainingOrders = new HashMap<>(hub.activeOrders());
        remainingOrders.put("machinery", remainingOrders.get("machinery").withSupply(0));
        remainingOrders.put("machinery_l2", remainingOrders.get("machinery_l2").withSupply(2_000_000));
        remainingOrders.put("metalworking_tools_l0", remainingOrders.get("metalworking_tools_l0").withSupply(100_000));
        var installedHub = hub.withInventory(current.turn(), 8_100_000, remainingOrders);
        current = current.withIndustrialFacilities(List.of(facility)).toBuilder()
                .commercialHubs(List.of(installedHub))
                .developmentKnowledge(DevelopmentKnowledge.empty().learn("owner", "machine_tool_manufacturing", 2)).build();
        var upgrade = DevelopedFactory.quote(current, "owner", "site", "machine_tool_manufacturing", 2, 1, facility);
        assertTrue(upgrade.valid(), upgrade.blocker());
        return new UpgradeFixture(current, facility, upgrade);
    }

    private GameState saveReload(GameState state) throws Exception {
        var manager = new SaveGameManager(saveDirectory);
        var file = manager.save("factory-receipts", state, 1, GameClock.START_TIME.toString());
        return manager.load(file.toFile()).toGameState(state.turn(), state.status());
    }

    private GameState world(double buyerCash) {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var old = new FactoryInstallation.Machine("metalworking_tools_l0", "metalworking", 0, 100,
                EquipmentRecoveryCatalog.outputsKgPerInputKg("metalworking_tools_l0"));
        var active = new FactoryInstallation.Machine("metalworking_tools_l1", "metalworking", 1, 100);
        var installation = new FactoryInstallation(2, 1, List.of(active), List.of(old), Map.of("steel", 25.0),
                Map.of("steel", Map.of("steel_scrap", 0.92)), Map.of("steel", 0.08));
        var equipment = new ProductionEquipment("factory-line", "PROCESSING", 100, 100, "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "earth", "machine_tool_manufacturing", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "industrial_worker", false, 0, equipment);
        var order = new MarketOrder("steel_scrap", 0, 1000, 2, 0);
        var hub = new CommercialHub("hub", "earth", 0, 1000, 0, 10, Map.of("steel_scrap", order));
        return GameState.builder().industrialFacilities(List.of(facility)).empires(List.of(owner)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", buyerCash))).build();
    }
}
