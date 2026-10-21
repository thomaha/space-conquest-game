package com.spaceconquest.engine.economy;
import com.spaceconquest.engine.CommercialHub;
import java.util.Map;
/** Paid collection of finite owned goods. */
final class HouseholdGoodsMarket {
    record Sale(HouseholdDurables goods, double credits) {}
    private HouseholdGoodsMarket() {}
    static Sale sell(long turn, String body, HouseholdDurables goods, Map<String, CommercialHub> hubs,
                     Map<String, MarketAccount> accounts) {
        var sale = LocalMaterialSales.sell(turn, body, goods.collected(), hubs, accounts);
        return new Sale(goods.afterSale(sale.remaining(), sale.credits()), sale.credits());
    }
}
