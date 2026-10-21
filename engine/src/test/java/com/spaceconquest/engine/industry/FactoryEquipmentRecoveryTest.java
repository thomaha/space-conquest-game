package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FactoryEquipmentRecoveryTest {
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

    private GameState world(double buyerCash) {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var old = new FactoryInstallation.Machine("metalworking_tools_l0", "metalworking", 0, 100,
                EquipmentRecoveryCatalog.outputsKgPerInputKg("metalworking_tools_l0"));
        var active = new FactoryInstallation.Machine("metalworking_tools_l1", "metalworking", 1, 100);
        var installation = new FactoryInstallation(2, 1, List.of(active), List.of(old));
        var equipment = new ProductionEquipment("factory-line", "PROCESSING", 100, 100, "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "earth", "machine_tool_manufacturing", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "industrial_worker", false, 0, equipment);
        var order = new MarketOrder("steel_scrap", 0, 1000, 2, 0);
        var hub = new CommercialHub("hub", "earth", 0, 1000, 0, 10, Map.of("steel_scrap", order));
        return GameState.builder().industrialFacilities(List.of(facility)).empires(List.of(owner)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", buyerCash))).build();
    }
}
