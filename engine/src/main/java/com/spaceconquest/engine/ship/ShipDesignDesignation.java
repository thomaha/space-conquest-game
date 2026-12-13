package com.spaceconquest.engine.ship;

/** Legal construction and engagement classification selected for a ship blueprint. */
public enum ShipDesignDesignation {
    CIVILIAN,
    MILITARY;

    public com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType constructionType() {
        return this == MILITARY
                ? com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY
                : com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.CIVILIAN;
    }
}
