package com.spaceconquest.frontend.empire;

import com.spaceconquest.frontend.LocalizationCatalog;

public enum Tab {
    ECONOMY("ui.tab.economy.name"),
    POLICIES("ui.tab.policies.name"),
    CABINET("ui.tab.cabinet.name"),
    PLANETS("ui.tab.planets.name"),
    STATIONS("ui.tab.stations.name"),
    CORPORATIONS("ui.tab.corporations.name"),
    MEGASTRUCTURES("ui.tab.megastructures.name");

    private final String fieldId;

    Tab(String fieldId) {
        this.fieldId = fieldId;
    }

    public String getDisplayName() {
        return LocalizationCatalog.text(fieldId);
    }
}
