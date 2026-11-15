package com.spaceconquest.frontend.empire;

import com.spaceconquest.frontend.LocalizationCatalog;

public enum SortOption {
    NAME_AZ("ui.planet.sort.name_az.name"),
    SYSTEM_NAME("ui.planet.sort.system_name.name"),
    POPULATION_DESC("ui.planet.sort.population_desc.name"),
    SIZE_DESC("ui.planet.sort.size_desc.name"),
    GRAVITY_DESC("ui.planet.sort.gravity_desc.name"),
    RESOURCES_DESC("ui.planet.sort.resources_desc.name");

    private final String fieldId;

    SortOption(String fieldId) {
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
