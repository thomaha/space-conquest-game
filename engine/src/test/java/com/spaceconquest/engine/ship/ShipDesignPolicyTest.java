package com.spaceconquest.engine.ship;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipDesignPolicyTest {
    @Test
    void civilianWeaponLimitIsConfigurableAndDoesNotRestrictMilitaryDesigns() {
        var policy = ShipDesignPolicy.current();
        int limit = policy.maximumCivilianWeaponModules();

        assertTrue(policy.allowsWeapons(ShipDesignDesignation.CIVILIAN, limit));
        assertFalse(policy.allowsWeapons(ShipDesignDesignation.CIVILIAN, limit + 1));
        assertTrue(policy.allowsWeapons(ShipDesignDesignation.MILITARY, limit + 1));
    }

    @Test
    void civilianCombatFitCanDefendButCannotInitiateAttack() {
        var civilian = design(ShipDesignDesignation.CIVILIAN);
        var military = design(ShipDesignDesignation.MILITARY);

        assertTrue(ShipCombatPolicy.canFireDefensively(civilian));
        assertFalse(ShipCombatPolicy.canInitiateAttack(civilian));
        assertTrue(ShipCombatPolicy.canInitiateAttack(military));
    }

    @Test
    void designLimitCountsInstalledWeaponModulesRatherThanTheirDamageOrFireRate() {
        String weapon = "mod_ship_guided_missile_launcher";
        var modules = java.util.List.of(weapon, weapon, weapon);

        assertFalse(ShipDesignPolicy.current().allowsDesign(ShipDesignDesignation.CIVILIAN, modules));
        assertTrue(ShipDesignPolicy.current().allowsDesign(ShipDesignDesignation.MILITARY, modules));
    }

    private static ShipDesign design(ShipDesignDesignation designation) {
        var weapon = ShipComponentCatalog.module("mod_ship_guided_missile_launcher");
        return new ShipDesign("test-" + designation, "Test", "owner", "general", "steel",
                java.util.List.of(weapon.id()), "steel", 0, 1, 0, 0, 0, 1, 0, 0,
                true, false, null, null, null, java.util.Map.of(), null, null,
                ShipMissionProfile.GENERAL_PURPOSE, null, null, designation);
    }
}
