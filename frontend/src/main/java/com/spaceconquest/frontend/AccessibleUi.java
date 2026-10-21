package com.spaceconquest.frontend;

import javafx.scene.Parent;

/** Shared opaque control surfaces prevent theme or inline colors from losing text contrast. */
public final class AccessibleUi {
    private static final String STYLESHEET = java.util.Objects.requireNonNull(AccessibleUi.class.getResource("/accessible-ui.css")).toExternalForm();
    private AccessibleUi() {}
    public static void apply(Parent root) {
        if (!root.getStyleClass().contains("accessible-ui")) root.getStyleClass().add("accessible-ui");
        if (!root.getStylesheets().contains(STYLESHEET)) root.getStylesheets().add(STYLESHEET);
    }
}
