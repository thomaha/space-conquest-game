package com.spaceconquest.frontend.empire;

import com.spaceconquest.frontend.LocalizationCatalog;

public enum EconomySubView {
    IMPERIAL("ui.economy.subview.imperial.name"),
    SYSTEM("ui.economy.subview.system.name");

    private final String fieldId;

    EconomySubView(String fieldId) {
        this.fieldId = fieldId;
    }

    public String getDisplayName() {
        return LocalizationCatalog.text(fieldId);
    }
}
