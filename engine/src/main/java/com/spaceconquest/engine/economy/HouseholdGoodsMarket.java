package com.spaceconquest.engine.economy;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import java.util.Map;
/** Paid collection of finite owned goods. */
final class HouseholdGoodsMarket {
    record Sale(HouseholdDurables goods, double credits, java.util.List<LocalMaterialSales.HubPayment> hubPayments) {
        Sale(HouseholdDurables goods, double credits) { this(goods, credits, java.util.List.of()); }
    }
    private HouseholdGoodsMarket() {}
    static Sale sell(GameState state, long turn, String body, HouseholdDurables goods, Map<String, CommercialHub> hubs,
                     Map<String, MarketAccount> accounts) {
        var sale = LocalMaterialSales.sell(state, turn, body, goods.collected(), hubs, accounts);
        return new Sale(goods.afterSale(sale.remaining(), sale.credits()), sale.credits(), sale.hubPayments());
    }
    static Sale sell(GameState state, long turn, String body, HouseholdDurables goods, Map<String, CommercialHub> hubs,
                     Map<String, MarketAccount> accounts, Map<String, Double> demandBasketCreditsByHub) {
        var sale = LocalMaterialSales.sell(state, turn, body, goods.collected(), hubs, accounts, false,
                demandBasketCreditsByHub);
        return new Sale(goods.afterSale(sale.remaining(), sale.credits()), sale.credits(), sale.hubPayments());
    }
    static Sale sell(long turn, String body, HouseholdDurables goods, Map<String, CommercialHub> hubs,
                     Map<String, MarketAccount> accounts) {
        var sale = LocalMaterialSales.sell(turn, body, goods.collected(), hubs, accounts);
        return new Sale(goods.afterSale(sale.remaining(), sale.credits()), sale.credits(), sale.hubPayments());
    }
}
