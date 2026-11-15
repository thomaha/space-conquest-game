package com.spaceconquest.frontend.empire;

import com.spaceconquest.frontend.LocalizationCatalog;

public enum FilterCategory {
    COLONIZED("ui.planet.filter.colonized.name"),
    UNCOLONIZED("ui.planet.filter.uncolonized.name"),
    COLONIZABLE("ui.planet.filter.colonizable.name"),
    ALL_BODIES("ui.planet.filter.all_bodies.name"),
    ONLY_PLANETS("ui.planet.filter.only_planets.name"),
    ONLY_MOONS("ui.planet.filter.only_moons.name");

    private final String fieldId;

    FilterCategory(String fieldId) {
        this.fieldId = fieldId;
    }

    public String getLabel() {
        return LocalizationCatalog.text(fieldId);
    }

    @Override
    public String toString() {
        return getLabel();
    }
}
