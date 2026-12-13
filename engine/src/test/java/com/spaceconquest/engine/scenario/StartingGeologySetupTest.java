package com.spaceconquest.engine.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Planet;
import java.util.List;
import org.junit.jupiter.api.Test;

class StartingGeologySetupTest {
    @Test void openingReservePolicyIsLoadedFromDataAndHasValidMaterialShares() {
        var setup = StartingGeologySetup.load();
        assertEquals("iron_ore", setup.ironMaterialId());
        assertEquals("water_ice", setup.iceMaterialId());
        assertEquals(1_000_000_000.0, setup.ironReserveKg());
        assertEquals(1.2, setup.ironGrade());
        assertFalse(setup.homeReservePopulationShares().isEmpty());
        assertTrue(setup.homeReservePopulationShares().keySet().containsAll(java.util.Set.of(
                "silicates", "aluminum_ore", "copper_ore", "carbon", "hydrocarbons", "nitrates",
                "phosphates", "potash", "rare_earth_fluorides", "silver_ore", "gold", "uranium_ore",
                "thorium_ore", "lithium_ore", "nickel_ore", "barite_ore")));
        assertEquals(100_000.0, setup.minimumHomeReserveKg());
        assertEquals(20.0, setup.homeReservePopulationMultiplier());
        assertEquals(1_000_000.0, setup.iceMinimumReserveKg());
        assertEquals(20.0, setup.iceReservePerPersonKg());
        assertEquals(1.0, setup.iceGrade());
    }

    @Test void onlyMaterialsDeclaredForTheHomeworldReceiveOpeningDeposits() {
        var setup = StartingGeologySetup.load();
        var home = new Planet("body", "Body", "", 1, 1, 1, 0, 1, "barren", "none", false, 0,
                List.of("copper_ore", "barite_ore", "water_ice"), List.of(), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("system"), List.of(), java.util.Map.of(), List.of(), List.of());

        var deposits = setup.homeDeposits(home, owner);

        assertEquals(java.util.Set.of("copper_ore", "barite_ore"),
                deposits.stream().map(d -> d.materialId()).collect(java.util.stream.Collectors.toSet()));
        assertNull(setup.ironDeposit(home, owner));
        assertEquals("water_ice", setup.iceDeposit(home, owner).materialId());
    }
}
