package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalMarketCreditTest {
    @Test
    void deliversMinedGoodsAgainstDemandAndRepaysCreditFromResaleReceipts() {
        var order = new MarketOrder("iron_ore", 0, 10, 2, 1);
        var hub = new CommercialHub("hub", "belt", 0, 1_000, 0, 10, Map.of("iron_ore", order));
        var hubs = new HashMap<>(Map.of(hub.id(), hub));
        var accounts = new HashMap<>(Map.of(hub.id(), new MarketAccount(hub.id(), 0)));
        var cargo = new OreInventory(java.util.List.of(new OreLot("iron_ore", "asteroid", 100,
                OreAssay.standard("iron_ore"))));

        var sale = LocalMaterialSales.sell(1, "belt", cargo, hubs, accounts);

        assertTrue(sale.credits() > 0);
        assertTrue(sale.remaining().massKg("iron_ore") < cargo.massKg("iron_ore"));
        assertEquals(sale.credits(), accounts.get(hub.id()).demandBackedCreditDebtCredits(), 1e-6);
        var repaid = accounts.get(hub.id()).receive(sale.credits());
        assertEquals(0, repaid.demandBackedCreditDebtCredits(), 1e-6);
    }

    @Test
    void doesNotBorrowWhenThereIsNoPostedDemand() {
        var order = new MarketOrder("iron_ore", 0, 0, 2, 0);
        var hub = new CommercialHub("hub", "belt", 0, 1_000, 0, 10, Map.of("iron_ore", order));
        var hubs = new HashMap<>(Map.of(hub.id(), hub));
        var accounts = new HashMap<>(Map.of(hub.id(), new MarketAccount(hub.id(), 0)));
        var cargo = new OreInventory(java.util.List.of(new OreLot("iron_ore", "asteroid", 100,
                OreAssay.standard("iron_ore"))));

        var sale = LocalMaterialSales.sell(1, "belt", cargo, hubs, accounts);

        assertEquals(0, sale.credits(), 1e-6);
        assertEquals(100, sale.remaining().massKg("iron_ore"), 1e-6);
        assertEquals(0, accounts.get(hub.id()).demandBackedCreditDebtCredits(), 1e-6);
    }
}
