package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BatteryPackRecyclingTest {
    @Test void spentSpacecraftPackSeparatesElectrodeAndMetalFeedsWithoutLosingElements() throws Exception {
        var recipe = IndustryRecipeCatalog.find("lco_battery_pack_recycling");
        assertNotNull(recipe);
        var equipment = ProductionWork.initialEquipment(recipe.applicationId());
        var facility = new IndustrialFacility("recycler", "earth", recipe.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, recipe.minTier(), equipment.referenceOperators(),
                equipment.operatorProfession(), false, 0);
        var plan = RefineryProcess.plan(GameState.builder().build(), facility, RefineryState.empty());
        assertEquals("", plan.blocker());
        assertTrue(plan.recipe().outputsKg().containsKey("spent_lco_electrodes"));
        assertTrue(plan.recipe().outputsKg().containsKey("steel_scrap"));
        assertTrue(plan.recipe().outputsKg().containsKey("aluminum_scrap"));
        assertTrue(plan.recipe().outputsKg().containsKey("copper_scrap"));
        assertTrue(IndustryRecipeCatalog.find("lco_electrode_shredding").inputsKg().containsKey("spent_lco_electrodes"));
        assertTrue(plan.residuePerBatch().massKg() > 0);

        var input = new TreeMap<>(plan.intakePerBatch().elementsKg());
        var output = new TreeMap<String, Double>();
        var materials = DataModelLoader.loadMaterials();
        plan.recipe().outputsKg().forEach((id, kg) -> {
            var material = materials.stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
            material.composition().forEach((element, percent) -> output.merge(element, kg * percent / 100, Double::sum));
        });
        plan.residuePerBatch().elementsKg().forEach((element, kg) -> output.merge(element, kg, Double::sum));
        var elements = new HashSet<>(input.keySet());
        elements.addAll(output.keySet());
        for (String element : elements)
            assertEquals(input.getOrDefault(element, 0.0), output.getOrDefault(element, 0.0), 1e-8, element);
    }
}
