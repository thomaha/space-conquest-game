package com.spaceconquest.frontend;

import javafx.scene.Node;
import javafx.scene.layout.*;

/** Percentage columns keep the browse/detail balance stable when the viewport changes. */
final class IndustryLayout {
    private IndustryLayout() {}
    static GridPane columns(Node listing, Node details, double listingPercent) {
        var grid = new GridPane(); grid.setMinSize(0, 0); grid.setHgap(8);
        var left = new ColumnConstraints(); left.setPercentWidth(listingPercent); left.setMinWidth(0);
        var right = new ColumnConstraints(); right.setPercentWidth(100 - listingPercent); right.setMinWidth(0);
        grid.getColumnConstraints().setAll(left, right);
        var row = new RowConstraints(); row.setPercentHeight(100); grid.getRowConstraints().add(row);
        grid.add(listing, 0, 0); grid.add(details, 1, 0); VBox.setVgrow(grid, Priority.ALWAYS);
        return grid;
    }
}
