package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MarketTariffPolicyTest {
    @Test
    void foreignBuyerPaysTariffAboveHubMarginAndTariffRemainsSeparate() {
        GameState state = state();
        CommercialHub hub = state.commercialHubs().getFirst();

        var quote = MarketTariffPolicy.quote(state, hub, "buyer", 100);
        var queue = new MarketPurchaseQueue(Map.of(new MarketPurchaseQueue.StockKey(hub.id(), "steel"), 5.0),
                Map.of("buyer", 1_000.0));
        queue.submit("buyer", hub.id(), "steel", 3, quote.totalPricePerKg(),
                quote.totalPricePerKg(), quote.hubPricePerKg(), quote.governmentId());
        var receipt = queue.settlePending().getFirst();

        assertEquals("government", quote.governmentId());
        assertEquals(120, quote.hubPricePerKg(), 1e-6);
        assertEquals(12, quote.tariffPerKg(), 1e-6);
        assertEquals(396, receipt.paymentCredits(), 1e-6);
        assertEquals(360, receipt.hubProceedsCredits(), 1e-6);
        assertEquals(36, receipt.tariffCredits(), 1e-6);
        assertEquals("government", receipt.tariffRecipientId());
    }

    @Test
    void controllingGovernmentDoesNotChargeItselfATariff() {
        var state = state();
        var quote = MarketTariffPolicy.quote(state, state.commercialHubs().getFirst(),
                "government", 100);

        assertNull(quote.governmentId());
        assertEquals(120, quote.totalPricePerKg(), 1e-6);
    }

    @Test
    void domesticCorporationUsesItsEmpireForTariffEligibility() {
        var state = state().toBuilder().corporations(List.of(new Corporation("company",
                "Company", "government", "earth", "INDUSTRIAL", 1_000,
                List.of(), List.of(), List.of()))).build();
        var quote = MarketTariffPolicy.quote(state, state.commercialHubs().getFirst(),
                "company", 100);

        assertNull(quote.governmentId());
        assertEquals(120, quote.totalPricePerKg(), 1e-6);
    }

    @Test
    void factoryInputCostPlanIncludesForeignPurchaseTariff() {
        var state = state().toBuilder().corporations(List.of(new Corporation("buyer",
                "Buyer", "outside", "earth", "INDUSTRIAL", 1_000, List.of(), List.of(), List.of())))
                .build();
        var facility = new IndustrialFacility("factory", "earth", "example_process", "buyer",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "industrial_worker", false, 0);

        var stock = com.spaceconquest.engine.industry.MaterialGradePolicy.marketStock(
                state, facility, state.commercialHubs().getFirst());

        assertEquals(132, stock.get("steel").pricePerKg(), 1e-6);
    }

    @Test
    void constructionPurchaseDebitsTariffSeparatelyFromHubProceeds() {
        GameState opening = state().toBuilder().corporations(List.of(new Corporation("buyer",
                "Buyer", "outside", "earth", "INDUSTRIAL", 1_000, List.of(), List.of(), List.of())))
                .build();

        var purchase = ConstructionMaterials.buyUpTo(opening, "earth", "buyer",
                Map.of("steel", 3.0));

        assertEquals(604, purchase.state().corporations().getFirst().liquidCapitalReserves(), 1e-6);
        assertEquals(136, purchase.state().empires().getFirst().treasuryCredits(), 1e-6);
        assertEquals(360, purchase.state().marketAccounts().stream()
                .filter(account -> "hub".equals(account.hubId())).findFirst().orElseThrow()
                .unsettledSalesCredits(), 1e-6);
        assertEquals(2, purchase.state().commercialHubs().getFirst()
                .activeOrders().get("steel").supplyKg(), 1e-6);
    }

    private GameState state() {
        var earth = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 12_742,
                "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1,
                "Yellow", List.of(earth), List.of());
        var government = new Empire("government", "Government", "human", "Individualist",
                100, 0.2, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var steel = new com.spaceconquest.engine.MarketOrder("steel", 5, 0, 100, 0);
        var fundedHub = new CommercialHub("hub", "earth", 0.10, 1_000, 5, 10,
                Map.of(steel.resourceId(), steel)).withTransactionProfitMarginRate(0.20);
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(government))
                .commercialHubs(List.of(fundedHub)).build();
    }
}
