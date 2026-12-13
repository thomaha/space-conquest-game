package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdArtisanInventory;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.FinancialDebtLedger;
import com.spaceconquest.engine.economy.FinancialPosting;
import com.spaceconquest.engine.economy.FinancialPostingBatch;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtisanActivityPanelTest {
    @BeforeAll
    static void startJavaFx() throws Exception {
        var ready = new CountDownLatch(1);
        try { Platform.startup(ready::countDown); } catch (IllegalStateException running) { ready.countDown(); }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
    }

    @Test
    void showsPopulationArtisansWithoutFacilityAccounts() throws Exception {
        var account = new HouseholdAccount("earth", "sol", "empire", "human", "farmer", 100,
                0, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0, null,
                new HouseholdEmployment(80, 0, 0, 0, 12, 0, Map.of("farming", 12L), 6.0), null, null, null,
                0, 0, 42, null,
                new HouseholdArtisanInventory(Map.of("wood_chips", 25.0), 2.5));
        var otherBody = new HouseholdAccount("mars", "sol", "empire", "human", "farmer", 60,
                0, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0, null,
                new HouseholdEmployment(50, 0, 0, 0, 8, 0), null, null, null,
                0, 0, 17, null, HouseholdArtisanInventory.empty());
        var sale = new FinancialPostingBatch("artisan-sale", 0, "HOUSEHOLD_MATERIAL_SALE",
                "artisan-fishing:earth/human/farmer:market", List.of(
                FinancialPosting.debit("HOUSEHOLD", account.key(), "CASH", 8),
                FinancialPosting.credit("HOUSEHOLD", account.key(), "RECYCLING_SALE_INCOME", 8),
                FinancialPosting.debit("MARKET_HUB", "market", "GOODS_PURCHASE_EXPENSE", 8),
                FinancialPosting.credit("MARKET_HUB", "market", "CASH", 8)));
        var otherSale = new FinancialPostingBatch("other-artisan-sale", 0, "HOUSEHOLD_MATERIAL_SALE",
                "artisan-mining:mars/human/farmer:market", List.of(
                FinancialPosting.debit("HOUSEHOLD", otherBody.key(), "CASH", 5),
                FinancialPosting.credit("HOUSEHOLD", otherBody.key(), "RECYCLING_SALE_INCOME", 5),
                FinancialPosting.debit("MARKET_HUB", "market", "GOODS_PURCHASE_EXPENSE", 5),
                FinancialPosting.credit("MARKET_HUB", "market", "CASH", 5)));
        var state = GameState.builder().householdAccounts(List.of(account, otherBody))
                .financialDebtLedger(new FinancialDebtLedger(List.of(), List.of(sale, otherSale))).build();
        var rendered = new java.util.concurrent.CompletableFuture<Void>();
        Platform.runLater(() -> {
            try {
                VBox panel = ArtisanActivityPanel.forBody(state, "earth");
                new Scene(panel, 700, 400);
                panel.applyCss();
                var card = (VBox) panel.lookup("#artisan-households-earth");
                assertTrue(card != null);
                String content = card.getChildren().stream().filter(Label.class::isInstance)
                        .map(Label.class::cast).map(Label::getText).reduce("", (left, right) -> left + "\n" + right);
                assertTrue(content.contains("12"));
                assertTrue(content.contains(String.format(Locale.getDefault(), "%.1f%%", 50.0)), content);
                assertTrue(content.contains("42"));
                assertTrue(content.contains(MaterialDisplayNames.name("wood_chips")));
                assertTrue(content.contains(LocalizationCatalog.text("ui.artisans.activity.artisan-fishing")), content);
                assertTrue(content.contains("8"), content);
                assertTrue(!content.contains(LocalizationCatalog.text("ui.artisans.activity.artisan-mining")), content);
            } catch (Throwable failure) {
                rendered.completeExceptionally(failure);
                return;
            }
            rendered.complete(null);
        });
        rendered.get(10, TimeUnit.SECONDS);
    }
}
