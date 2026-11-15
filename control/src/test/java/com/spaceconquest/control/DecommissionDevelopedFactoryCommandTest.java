package com.spaceconquest.control;

import com.spaceconquest.control.command.DecommissionDevelopedFactoryCommand;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DecommissionDevelopedFactoryCommandTest {
    @Test void decommissionedSolarPlantReturnsPanelFeedstockToItsLocalMarket() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(item -> "solar_power".equals(item.id())).findFirst().orElseThrow();
        var generation = application.development().generation(1);
        var materials = generation.size(1).materialsKg();
        var outputs = new HashMap<String, Map<String, Double>>();
        var residuals = new HashMap<String, Double>();
        generation.constructionRecoveryProfiles().forEach((material, profile) -> {
            outputs.put(material, profile.outputsKgPerInputKg());
            residuals.put(material, profile.residualKgPerInputKg());
        });
        var installation = new FactoryInstallation(1, 1, List.of(), List.of(), materials, outputs, residuals);
        var equipment = new ProductionEquipment("solar-plant", "POWER", 100, 100, "technician", 1, 1, 1, installation);
        var plant = new IndustrialFacility("solar-plant", "earth", "solar_power", "owner", IndustrialFacility.PUBLIC_STATE,
                1, 100, "technician", false, 0, equipment);
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var orders = new HashMap<String, MarketOrder>();
        for (var profile : generation.constructionRecoveryProfiles().values()) {
            profile.outputsKgPerInputKg().keySet().forEach(id -> orders.put(id, new MarketOrder(id, 0, 1e9, 1, 0)));
        }
        var hub = new CommercialHub("hub", "earth", 0, 1e9, 0, 10, orders);
        var state = GameState.builder().industrialFacilities(List.of(plant)).empires(List.of(owner)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9))).build();

        var command = new DecommissionDevelopedFactoryCommand("owner", "solar-plant");
        var quote = command.quote(state);

        assertTrue(quote.ready(), quote.blockers().toString());
        assertEquals(materials.get("photovoltaic_panel_stock"), quote.sale().materialsKg()
                .get("used_photovoltaic_panel_stock"), 1e-8);
        var finished = command.apply(state);
        assertTrue(finished.industrialFacilities().isEmpty());
        assertEquals(quote.sale().materialsKg().get("used_photovoltaic_panel_stock"), finished.commercialHubs()
                .getFirst().activeOrders().get("used_photovoltaic_panel_stock").supplyKg(), 1e-8);
    }

    @Test void settledLocalScrapSaleRemovesFactoryAndItsOperatingAccount() {
        var command = new DecommissionDevelopedFactoryCommand("owner", "factory");
        var state = world(100, 1000);
        var quote = command.quote(state);
        assertTrue(quote.ready(), quote.blockers().toString());

        var result = command.apply(state);

        assertTrue(result.industrialFacilities().isEmpty());
        assertTrue(result.industryAccounts().isEmpty());
        assertEquals(100, result.commercialHubs().getFirst().currentStoredWeightKg());
        assertEquals(100, result.commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());
        assertEquals(quote.sale().credits(), result.empires().getFirst().treasuryCredits());
        assertTrue(result.marketAccounts().getFirst().unsettledSalesCredits() < 1000);
    }

    @Test void incompleteRecoverySaleLeavesFactoryAndReceiptUntouched() {
        var command = new DecommissionDevelopedFactoryCommand("owner", "factory");
        var state = world(100, 0);

        var blockedQuote = command.quote(state);
        assertFalse(command.validate(state));
        assertTrue(blockedQuote.blockerData().stream().anyMatch(blocker -> blocker.code()
                == com.spaceconquest.control.command.DecommissionDevelopedFactoryQuote.BlockerCode.STORAGE_CAPACITY));
        assertSame(state, command.apply(state));
        assertEquals(1, state.industrialFacilities().size());
        assertEquals(Map.of("steel", 100.0), DevelopedFactory.installation(state.industrialFacilities().getFirst()).embodiedMaterialsKg());
    }

    @Test void residueIsReportedForDisposalAndExcludedFromSale() {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var installation = new FactoryInstallation(1, 1, List.of(), List.of(), Map.of("steel", 100.0),
                Map.of("steel", Map.of("steel_scrap", 0.8)), Map.of("steel", 0.2));
        var equipment = new ProductionEquipment("factory-line", "PROCESSING", 100, 10, "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "earth", "uranium_groundwater_extraction", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0, equipment);
        var order = new MarketOrder("steel_scrap", 0, 1000, 1, 0);
        var hub = new CommercialHub("hub", "earth", 0, 1000, 0, 10, Map.of("steel_scrap", order));
        var state = GameState.builder().industrialFacilities(List.of(facility)).empires(List.of(owner)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", 1000))).build();

        var quote = new DecommissionDevelopedFactoryCommand("owner", "factory").quote(state);

        assertTrue(quote.ready(), quote.blockers().toString());
        assertEquals(Map.of("steel_scrap", 80.0), quote.sale().materialsKg());
        assertEquals(Map.of("steel", 20.0), quote.residualMaterialsKg());
    }

    @Test void decommissioningRetainsTheGradeOfHigherGradeConstructionStock() {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
        var installation = new FactoryInstallation(1, 1, List.of(), List.of(),
                Map.of("formed_ship_structure", 100.0),
                Map.of("formed_ship_structure", Map.of("steel_scrap", 0.8)),
                Map.of("formed_ship_structure", 0.2))
                .withInstalledMaterialSources(Map.of("formed_ship_structure_l10", 100.0));
        var equipment = new ProductionEquipment("factory-line", "PROCESSING", 100, 10,
                "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "earth", "uranium_groundwater_extraction", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0, equipment);
        var hub = new CommercialHub("hub", "earth", 0, 1000, 0, 10,
                Map.of("steel_scrap", new MarketOrder("steel_scrap", 0, 1000, 1, 0)));
        var state = GameState.builder().industrialFacilities(List.of(facility)).empires(List.of(owner))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 1000))).build();

        var quote = new DecommissionDevelopedFactoryCommand("owner", "factory").quote(state);

        assertTrue(quote.ready(), quote.blockers().toString());
        assertEquals(Map.of("steel_scrap", 80.0), quote.sale().materialsKg());
        assertEquals(Map.of("formed_ship_structure_l10", 20.0), quote.residualMaterialsKg());
    }

    @Test void decommissioningUsesTheRecoveryRouteCapturedForEachConstructionGeneration() {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
        var receipts = List.of(
                new FactoryConstructionMaterialReceipt("steel", 60,
                        Map.of("steel_scrap", 0.7), 0.3),
                new FactoryConstructionMaterialReceipt("steel", 40,
                        Map.of("aluminum_scrap", 0.5), 0.5));
        var installation = new FactoryInstallation(2, 1, List.of(), List.of(),
                Map.of("steel", 100.0), Map.of("steel", Map.of("steel_scrap", 0.9)),
                Map.of("steel", 0.1), Map.of(), Map.of("steel", 100.0), receipts);
        var equipment = new ProductionEquipment("factory-line", "PROCESSING", 100, 10,
                "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "earth", "uranium_groundwater_extraction", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0, equipment);
        var orders = Map.of(
                "steel_scrap", new MarketOrder("steel_scrap", 0, 1000, 1, 0),
                "aluminum_scrap", new MarketOrder("aluminum_scrap", 0, 1000, 1, 0));
        var hub = new CommercialHub("hub", "earth", 0, 1000, 0, 10, orders);
        var state = GameState.builder().industrialFacilities(List.of(facility)).empires(List.of(owner))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 1000))).build();

        var quote = new DecommissionDevelopedFactoryCommand("owner", "factory").quote(state);

        assertTrue(quote.ready(), quote.blockers().toString());
        assertEquals(Map.of("steel_scrap", 42.0, "aluminum_scrap", 20.0), quote.sale().materialsKg());
        assertEquals(Map.of("steel", 38.0), quote.residualMaterialsKg());
    }

    @Test void decommissioningCountsConstructionStockAndInstalledMachineryOnceEach() {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
        var machine = new FactoryInstallation.Machine("metalworking_tools_l0", "metalworking", 0, 50,
                EquipmentRecoveryCatalog.outputsKgPerInputKg("metalworking_tools_l0"));
        var sources = Map.of("steel", 100.0, "metalworking_tools_l0", 50.0);
        var installation = new FactoryInstallation(1, 1, List.of(machine), List.of(),
                Map.of("steel", 100.0), Map.of("steel", Map.of("steel_scrap", 0.8)),
                Map.of("steel", 0.2), MaterialGradeReceipt.byFamilyAndGrade(sources), sources,
                List.of(new FactoryConstructionMaterialReceipt("steel", 100,
                        Map.of("steel_scrap", 0.8), 0.2)));
        var equipment = new ProductionEquipment("factory-line", "PROCESSING", 100, 10,
                "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "earth", "uranium_groundwater_extraction", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0, equipment);
        var hub = new CommercialHub("hub", "earth", 0, 1000, 0, 10,
                Map.of("steel_scrap", new MarketOrder("steel_scrap", 0, 1000, 1, 0)));
        var state = GameState.builder().industrialFacilities(List.of(facility)).empires(List.of(owner))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 1000))).build();

        var quote = new DecommissionDevelopedFactoryCommand("owner", "factory").quote(state);

        assertTrue(quote.ready(), quote.blockers().toString());
        assertEquals(130, quote.sale().materialsKg().get("steel_scrap"), 1e-8);
        assertEquals(Map.of("steel", 20.0), quote.residualMaterialsKg());
    }

    private GameState world(double buyerCash, double buyerStorage) {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var installation = new FactoryInstallation(1, 1, List.of(), List.of(), Map.of("steel", 100.0),
                Map.of("steel", Map.of("steel_scrap", 1.0)), Map.of("steel", 0.0));
        var equipment = new ProductionEquipment("factory-line", "PROCESSING", 100, 10, "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "earth", "uranium_groundwater_extraction", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0, equipment);
        var order = new MarketOrder("steel_scrap", 0, 1000, 1, 0);
        var hub = new CommercialHub("hub", "earth", 0, buyerStorage, 0, 10, Map.of("steel_scrap", order));
        var account = new IndustryAccount("factory", Map.of(), Map.of(), Map.of(), 0, 0, 0, 0, 0, 0);
        return GameState.builder().industrialFacilities(List.of(facility)).industryAccounts(List.of(account)).empires(List.of(owner))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", buyerCash))).build();
    }
}
