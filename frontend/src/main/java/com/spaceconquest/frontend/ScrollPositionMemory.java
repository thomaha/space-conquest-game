package com.spaceconquest.frontend;

import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Remembers nested vertical scroll positions while a view refreshes its content nodes. */
public final class ScrollPositionMemory {
    private final Map<Object, List<Double>> positions = new HashMap<>();

    public void remember(Object key, Parent content) {
        List<ScrollPane> panes = findPanes(content);
        if (!panes.isEmpty()) positions.put(key, panes.stream().map(ScrollPane::getVvalue).toList());
    }

    public void restore(Object key, Parent content) {
        List<Double> saved = positions.get(key);
        if (saved == null) return;
        Platform.runLater(() -> {
            List<ScrollPane> panes = findPanes(content);
            for (int i = 0; i < Math.min(panes.size(), saved.size()); i++) panes.get(i).setVvalue(saved.get(i));
        });
    }

    private List<ScrollPane> findPanes(Parent parent) {
        List<ScrollPane> panes = new ArrayList<>();
        collect(parent, panes);
        return panes;
    }

    private void collect(Parent parent, List<ScrollPane> panes) {
        for (var child : parent.getChildrenUnmodifiable()) {
            if (child instanceof ScrollPane pane) panes.add(pane);
            if (child instanceof Parent nested) collect(nested, panes);
        }
    }
}
