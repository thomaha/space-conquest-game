package com.spaceconquest.engine.industry;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConstructionMaterialMaintenanceTest {
    @Test
    void appliesAnnualReplacementToEveryEmbodiedMaterialAndConsumesAvailableStock() {
        var constructionBill = Map.of("steel", 1_000.0, "refined_copper", 400.0,
                "photovoltaic_panel_stock", 100_000.0);
        var stock = Map.of("steel", 100.0, "refined_copper", 40.0, "photovoltaic_panel_stock", 20.0,
                "nickel_ore", 900.0);

        var requirements = ConstructionMaterialMaintenance.dailyReplacementRequirements(constructionBill);
        var remaining = ConstructionMaterialMaintenance.consumeAvailable(stock, requirements);

        assertEquals(constructionBill.size(), requirements.size());
        constructionBill.forEach((material, massKg) -> assertEquals(massKg
                * ConstructionMaterialMaintenance.annualReplacementFraction()
                / ConstructionMaterialMaintenance.daysPerYear(),
                requirements.get(material), 1e-12));
        assertEquals(100 - requirements.get("steel"), remaining.get("steel"), 1e-12);
        assertEquals(40 - requirements.get("refined_copper"), remaining.get("refined_copper"), 1e-12);
        assertEquals(20 - requirements.get("photovoltaic_panel_stock"),
                remaining.get("photovoltaic_panel_stock"), 1e-12);
        assertEquals(900, remaining.get("nickel_ore"), 1e-12);
    }

    @Test
    void missingReplacementStockNeverConsumesUnrelatedInventory() {
        var bill = Map.of("steel", 1_000.0);
        var remaining = ConstructionMaterialMaintenance.consumeAvailable(Map.of("nickel_ore", 100.0),
                ConstructionMaterialMaintenance.dailyReplacementRequirements(bill));

        assertEquals(Map.of("nickel_ore", 100.0), remaining);
    }

    @Test
    void partialDailyReplacementFundingCausesGradualAnnualWear() {
        double condition = 1.0;
        for (int day = 0; day < (int) ConstructionMaterialMaintenance.daysPerYear(); day++)
            condition = ConstructionMaterialMaintenance.conditionAfterDailyCoverage(condition, 0.2);

        assertEquals(1.0 - ConstructionMaterialMaintenance.equipmentAnnualReplacementFraction() * 0.8
                        * Math.floor(ConstructionMaterialMaintenance.daysPerYear())
                        / ConstructionMaterialMaintenance.daysPerYear(),
                condition, 1e-12);
        assertEquals(1.0, ConstructionMaterialMaintenance.conditionAfterDailyCoverage(1.0, 1.0), 1e-12);
    }
}
