package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.OreInventory;
import java.util.*;

/** One-body paid collection and shared exposure to uncollected domestic wastewater. */
final class HouseholdWaterService {
    private HouseholdWaterService() {}
    record Settlement(HouseholdWater water, double credits,
                      List<LocalMaterialSales.HubPayment> hubPayments) {
        Settlement(HouseholdWater water, double credits) { this(water, credits, List.of()); }
        Settlement { hubPayments = hubPayments == null ? List.of() : List.copyOf(hubPayments); }
    }
    static Settlement settle(GameState state, long turn, String body, HouseholdWater previous, double required,
                             OreInventory bought, Map<String, CommercialHub> hubs,
                             Map<String, MarketAccount> markets) {
        return settle(state, turn, body, previous, required, bought, hubs, markets,
                HouseholdWaterPolicy.load().wastewaterFraction());
    }
    static Settlement settle(GameState state, long turn, String body, HouseholdWater previous, double required,
                             OreInventory bought, Map<String, CommercialHub> hubs,
                             Map<String, MarketAccount> markets, double wastewaterFraction) {
        return settle(state, turn, body, previous, required, bought, hubs, markets, wastewaterFraction,
                new HashMap<>());
    }
    static Settlement settle(GameState state, long turn, String body, HouseholdWater previous, double required,
                             OreInventory bought, Map<String, CommercialHub> hubs,
                             Map<String, MarketAccount> markets, double wastewaterFraction,
                             Map<String, Double> demandBasketCreditsByHub) {
        var consumed = previous.consumed(turn, required, bought, wastewaterFraction);
        var sale = LocalMaterialSales.sell(state, turn, body, consumed.wastewater(), hubs, markets, true,
                demandBasketCreditsByHub);
        return new Settlement(new HouseholdWater(turn, sale.remaining(), consumed.releasedElementsKg(),
                required, consumed.purchasedKg(), sale.credits(), consumed.sanitationCoverage(),
                consumed.unmanagedWasteDisposedKg()), sale.credits(),
                sale.hubPayments());
    }
    static Settlement settle(long turn, String body, HouseholdWater previous, double required, OreInventory bought,
                             Map<String, CommercialHub> hubs, Map<String, MarketAccount> markets) {
        var consumed = previous.consumed(turn, required, bought);
        var sale = LocalMaterialSales.sell(turn, body, consumed.wastewater(), hubs, markets, true);
        return new Settlement(new HouseholdWater(turn, sale.remaining(), consumed.releasedElementsKg(),
                required, consumed.purchasedKg(), sale.credits(), consumed.sanitationCoverage(),
                consumed.unmanagedWasteDisposedKg()), sale.credits(),
                sale.hubPayments());
    }
    static List<HouseholdAccount> sanitation(List<HouseholdAccount> accounts) {
        return sanitation(accounts, Set.of());
    }

    static List<HouseholdAccount> sanitation(List<HouseholdAccount> accounts, Set<String> orbitalBodyIds) {
        var held = new HashMap<String, Double>(); var needs = new HashMap<String, Double>();
        for (var a : accounts) {
            String key = a.bodyId();
            held.merge(key, a.water().wastewater().lots().stream().mapToDouble(l -> l.massKg()).sum(), Double::sum);
            if (a.headcount() > 0) needs.merge(key, a.water().requiredKg(), Double::sum);
        }
        var policy = HouseholdWaterPolicy.load();
        return accounts.stream().map(a -> {
            String key = a.bodyId();
            double captureFraction = orbitalBodyIds.contains(key)
                    ? policy.orbitalWastewaterFraction() : policy.wastewaterFraction();
            double buffer = needs.getOrDefault(key, 0.0) * captureFraction * policy.backlogBufferDays();
            double stock = held.getOrDefault(key, 0.0);
            double met = buffer <= 0 ? (stock == 0 ? 1 : 0) : Math.clamp(2 - stock / buffer, 0, 1);
            return a.withWater(a.water().withSanitation(a.water().requiredKg() == 0 ? 1 : met));
        }).toList();
    }
}
