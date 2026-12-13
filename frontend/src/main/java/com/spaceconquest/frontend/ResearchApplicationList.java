package com.spaceconquest.frontend;

import com.spaceconquest.engine.Technology;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

import java.util.List;

/** Shows the practical capabilities included in a research discovery. */
final class ResearchApplicationList {
    private ResearchApplicationList() {}

    static VBox create(Technology technology, List<Technology> catalog) {
        var contents = new VBox(8);
        var granted = technology.baselineApplications();
        var further = ResearchChoiceBrowser.separatelyResearchedApplications(technology, catalog);
        addApplicationList(contents, "ui.technology.application_list.granted", granted);
        addApplicationList(contents, "ui.technology.application_list.research", further);
        return contents;
    }

    private static void addApplicationList(VBox contents, String titleField, List<String> applicationIds) {
        if (applicationIds.isEmpty()) return;
        var names = applicationIds.stream().map(TechnologyDisplayNames::application).toList();
        var descriptions = applicationIds.stream().map(ResearchApplicationList::description).toList();
        String title = LocalizationCatalog.format(titleField, names.size());
        var heading = new Label(title);
        heading.setWrapText(true);
        AccessibleUi.apply(heading);
        var list = new ListView<String>();
        list.setId("technology-applications-" + applicationIds.getFirst());
        list.getItems().setAll(names);
        list.setCellFactory(ignored -> descriptionCell(descriptions));
        double listHeight = Math.min(224, Math.max(52, names.size() * 28.0));
        list.setPrefHeight(listHeight);
        list.setMinHeight(Math.min(52, listHeight));
        list.setMaxHeight(224);
        list.setAccessibleText(title);
        AccessibleUi.apply(list);
        contents.getChildren().addAll(heading, list);
    }

    private static ListCell<String> descriptionCell(List<String> descriptions) {
        return new ListCell<>() {
            @Override
            protected void updateItem(String name, boolean empty) {
                super.updateItem(name, empty);
                int index = getIndex();
                if (empty || name == null || index < 0 || index >= descriptions.size()) {
                    setText(null);
                    setTooltip(null);
                    setAccessibleText(null);
                    setAccessibleHelp(null);
                    return;
                }
                String description = descriptions.get(index);
                setText(name);
                setTooltip(description.isBlank() ? null : new Tooltip(description));
                setAccessibleText(name);
                setAccessibleHelp(description);
            }
        };
    }

    private static String description(String applicationId) {
        return LocalizationCatalog.text("application." + applicationId + ".description");
    }
}
