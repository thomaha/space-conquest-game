package com.spaceconquest.engine.ship;

/** Distinguishes deliberate attack authority from defensive combat capability. */
public final class ShipCombatPolicy {
    private ShipCombatPolicy() { }

    public static boolean canInitiateAttack(ShipDesign design) {
        return design != null && design.designation() == ShipDesignDesignation.MILITARY
                && ShipCapabilities.combat(design);
    }

    /** Civilian designs retain automatic defensive fire when their installed hardware supports it. */
    public static boolean canFireDefensively(ShipDesign design) {
        return ShipCapabilities.combat(design);
    }
}
