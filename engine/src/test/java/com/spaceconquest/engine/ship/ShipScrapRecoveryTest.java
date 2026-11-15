package com.spaceconquest.engine.ship;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShipScrapRecoveryTest {
    @Test
    void importedSalvagePaysTariffOnHubPriceAndMarginToTheLocalGovernment() throws Exception {
        var seller = new Empire("seller", "Seller", "human", "Individualist", 100,
                0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var government = new Empire("government", "Government", "human", "Individualist", 100,
                0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var hub = new CommercialHub("hub", "earth", 0.10, 10_000, 0, 10,
                Map.of("steel_scrap", new MarketOrder("steel_scrap", 0, 0, 2, 0)))
                .withTransactionProfitMarginRate(0.20);
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems())
                .empires(List.of(seller, government)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", 10_000))).build();

        var sale = ShipRetirementSalvage.quote(state, "seller", "earth",
                Map.of("steel_scrap", 10.0), com.spaceconquest.engine.industry.OreInventory.empty());
        var settled = ShipRetirementSalvage.settle(state, "seller", sale);

        assertTrue(sale.ready(), sale.blockers().toString());
        assertEquals("government", sale.tariffRecipient());
        assertTrue(sale.tariffCredits() > 0);
        assertEquals(sale.credits() + sale.tariffCredits(), sale.buyerPaymentCredits(), 1e-6);
        assertEquals(100 + sale.credits(), settled.empires().stream()
                .filter(empire -> "seller".equals(empire.id())).findFirst().orElseThrow()
                .treasuryCredits(), 1e-6);
        assertEquals(100 + sale.tariffCredits(), settled.empires().stream()
                .filter(empire -> "government".equals(empire.id())).findFirst().orElseThrow()
                .treasuryCredits(), 1e-6);
    }

    @Test void retiredModulesCanRouteTheirRecoveredMassIntoAnApplicationDefinedFeedstock() throws Exception {
        var rules = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.hullTechnology() != null && a.hullTechnology().baseline())
                .findFirst().orElseThrow().hullTechnology().retirementTechnology();
        var battery = ShipApplicationProduction.technologyModule("mod_ship_battery");
        assertEquals("spent_lco_battery_packs", battery.retirementFeedstockId());
        var installation = new ShipComponentInstallation("battery", battery, "batteries",
                new ShipProductionReceipt(battery.materialCostsKg(), 1), 1);
        var empty = new ShipProductionReceipt(Map.of(), 0);
        var assembly = new ShipBlueprintAssembly(empty, empty, empty, List.of(installation));
        var frame = new ShipHullFrame("frame", "Frame", 1, "steel", 1000, 1);
        var design = new ShipDesign("design", "Design", "owner", "CARGO_TRANSPORT", "steel", List.of(battery.id()),
                "steel", 0, 4500, 100, 0, 0, 1, 0, 0, true, false,
                ShipManufacturingProfile.baseline(), null, null, Map.of(), frame, assembly);
        var ship = new ShipInstance("ship", "design", "owner", ShipConstructionProcessor.COMMISSIONED_HULL_HEALTH,
                0, 0, Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS);
        var recovered = ShipRetirementSalvage.materials(design, ship, rules);
        assertEquals(3500 * rules.componentRecoveryFraction(), recovered.get("spent_lco_battery_packs"), 1e-8);
        assertFalse(recovered.containsKey("lco_electrode_assemblies"));
        assertFalse(recovered.containsKey("battery_lithium_ion_electrolyte"));
    }

    @Test void applicationMappedHardwareProducesPaidLocalScrapWhileCargoKeepsItsIdentity() throws Exception {
        var materials = DataModelLoader.loadMaterials();
        var rules = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.hullTechnology() != null && a.hullTechnology().baseline())
                .findFirst().orElseThrow().hullTechnology().retirementTechnology();
        assertEquals("steel_scrap", rules.recoveredMaterialIds().get("steel_armor_plate"));
        assertEquals("aluminum_structural_scrap", rules.recoveredMaterialIds().get("formed_ship_structure"));
        assertTrue(rules.recoveredMaterialIds().keySet().containsAll(HullTechnology.baselineStructuralMaterialIds()));
        rules.validateMaterials(materials);
        var empty = new ShipProductionReceipt(Map.of(), 0);
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of("steel_armor_plate", 1000.0), 1), empty, empty, List.of());
        var frame = new ShipHullFrame("frame", "Frame", 1, "steel_armor_plate", 1000, 1);
        var design = new ShipDesign("design", "Design", "owner", "CARGO_TRANSPORT", "steel_armor_plate", List.of(),
                "steel", 0, 1000, 100, 0, 0, 1, 0, 0, true, false,
                ShipManufacturingProfile.baseline(), null, null, Map.of(), frame, assembly);
        var ship = new ShipInstance("ship", "design", "owner", ShipConstructionProcessor.COMMISSIONED_HULL_HEALTH,
                0, 0, Map.of("steel", 10.0), 0, "", ShipInstance.MODE_CONSCIOUS);
        var recovered = ShipRetirementSalvage.materials(design, ship, rules);
        assertEquals(Map.of("steel_scrap", 1000 * rules.frameRecoveryFraction(), "steel", 10.0), recovered);
        assertThrows(UnsupportedOperationException.class, () -> rules.recoveredMaterialIds().put("steel", "carbon"));
        assertThrows(IllegalArgumentException.class, () -> new ShipRetirementTechnology(1, 1, 1, 1,
                Map.of("steel", "carbon")).validateMaterials(materials));
        var mapper = new ObjectMapper();
        assertEquals(rules, mapper.readValue(mapper.writeValueAsBytes(rules), ShipRetirementTechnology.class));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var hub = new CommercialHub("hub", "earth", 0, 100000, 0, 10,
                Map.of("steel_scrap", new MarketOrder("steel_scrap", 0, 0, 2, 0), "steel", new MarketOrder("steel", 0, 0, 3, 0)));
        var unfunded = GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems())
                .commercialHubs(List.of(hub)).build();
        assertFalse(ShipRetirementSalvage.quote(unfunded, "earth", recovered).ready());
        var funded = unfunded.withMarketAccounts(List.of(new MarketAccount("hub", 10000)));
        var sale = ShipRetirementSalvage.quote(funded, "earth", recovered);
        assertTrue(sale.ready(), sale.blockers().toString());
        var settled = ShipRetirementSalvage.settle(funded, "owner", sale);
        assertEquals(recovered.get("steel_scrap"), settled.commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());
        assertEquals(10000 - sale.buyerPaymentCredits(), settled.marketAccounts().getFirst().unsettledSalesCredits(), 1e-8);
        assertEquals(100 + sale.credits(), settled.empires().getFirst().treasuryCredits(), 1e-8);
    }
}
