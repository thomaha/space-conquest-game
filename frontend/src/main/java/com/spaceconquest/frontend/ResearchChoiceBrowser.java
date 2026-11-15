package com.spaceconquest.frontend;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Button;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Filters already eligible choices without changing staged allocations or game state. */
final class ResearchChoiceBrowser {
    record Choice(String name, String description, Node card, boolean application, String group) {}
    private static final java.util.Properties GROUPS = loadGroups();
    private ResearchChoiceBrowser() {}

    static String group(String technologyId, String targetId) {
        return GROUPS.getProperty(targetId, GROUPS.getProperty(technologyId, "other"));
    }

    static java.util.Set<String> groupIds() {
        return GROUPS.stringPropertyNames().stream().map(GROUPS::getProperty)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static java.util.Properties loadGroups() {
        var groups = new java.util.Properties();
        try (var input = ResearchChoiceBrowser.class.getResourceAsStream("/research-groups.properties")) {
            if (input == null) throw new java.io.IOException("Missing research-groups.properties");
            groups.load(input);
            return groups;
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private static String groupName(String group) {
        return LocalizationCatalog.text("ui.technology.group." + group);
    }

    static VBox create(List<Choice> choices, String previousSearch, Consumer<String> remember,
                       String previousCategory, Consumer<String> rememberCategory,
                       String previousSubject, Consumer<String> rememberSubject) {
        var collator = Collator.getInstance(Locale.getDefault());
        var orderedChoices = choices.stream()
                .sorted(Comparator.comparing((Choice choice) -> groupName(choice.group()), collator)
                        .thenComparing(Choice::group)
                        .thenComparing(Choice::name, collator))
                .toList();
        var category = new ComboBox<String>();
        category.setId("research-choice-category");
        category.getItems().setAll("all", "foundational", "application");
        category.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String value) {
                return value == null ? "" : LocalizationCatalog.text("ui.technology.category." + value);
            }
            @Override public String fromString(String value) { return null; }
        });
        category.setValue(category.getItems().contains(previousCategory) ? previousCategory : "all");
        category.setAccessibleText(LocalizationCatalog.text("ui.technology.category_label"));
        var subject = new ComboBox<String>();
        subject.setId("research-choice-subject");
        subject.getItems().add("all");
        orderedChoices.stream().map(Choice::group).distinct().forEach(subject.getItems()::add);
        if (!subject.getItems().contains(previousSubject)) subject.getItems().add(previousSubject);
        subject.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String value) {
                if (value == null) return "";
                return "all".equals(value) ? LocalizationCatalog.text("ui.technology.subject_all") : groupName(value);
            }
            @Override public String fromString(String value) { return null; }
        });
        subject.setValue(previousSubject);
        subject.setAccessibleText(LocalizationCatalog.text("ui.technology.subject_label"));
        var search = new TextField(previousSearch);
        search.setId("research-choice-search");
        search.setPromptText(LocalizationCatalog.text("ui.technology.search_prompt"));
        search.setAccessibleText(LocalizationCatalog.text("ui.technology.search_prompt"));
        var count = new Label();
        count.setId("research-choice-count");
        var rows = new VBox(8);
        Runnable filter = () -> {
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            var matches = orderedChoices.stream()
                    .filter(choice -> "all".equals(subject.getValue()) || choice.group().equals(subject.getValue()))
                    .filter(choice -> "all".equals(category.getValue())
                    || choice.application() == "application".equals(category.getValue())).filter(choice ->
                    (choice.name() + " " + choice.description()).toLowerCase(Locale.ROOT).contains(query)).toList();
            var groupedRows = new java.util.ArrayList<Node>();
            String previousGroup = null;
            for (var choice : matches) {
                if (!choice.group().equals(previousGroup)) {
                    var heading = new Label(groupName(choice.group()));
                    heading.setId("research-group-" + choice.group());
                    heading.setFont(javafx.scene.text.Font.font(heading.getFont().getFamily(),
                            javafx.scene.text.FontWeight.BOLD, heading.getFont().getSize()));
                    groupedRows.add(heading);
                    previousGroup = choice.group();
                }
                groupedRows.add(choice.card());
            }
            rows.getChildren().setAll(groupedRows);
            count.setText(LocalizationCatalog.format("ui.technology.search_count", matches.size(), choices.size()));
            if (matches.isEmpty()) {
                var empty = new Label(LocalizationCatalog.text(choices.isEmpty()
                        ? "ui.technology.no_selectable_research" : "ui.technology.search_empty"));
                empty.setWrapText(true);
                rows.getChildren().add(empty);
            }
            remember.accept(search.getText());
            rememberCategory.accept(category.getValue());
            rememberSubject.accept(subject.getValue());
        };
        search.textProperty().addListener((observable, oldValue, value) -> filter.run());
        category.valueProperty().addListener((observable, oldValue, value) -> filter.run());
        subject.valueProperty().addListener((observable, oldValue, value) -> filter.run());
        var reset = new Button(LocalizationCatalog.text("ui.technology.reset_filters"));
        reset.setOnAction(event -> { category.setValue("all"); subject.setValue("all"); search.clear(); });
        filter.run();
        var root = new VBox(8, new FlowPane(8, 8, subject, category, reset), search, count, rows);
        root.setMinWidth(0);
        search.setMaxWidth(Double.MAX_VALUE);
        search.prefWidthProperty().bind(javafx.beans.binding.Bindings.max(120, root.widthProperty().subtract(16)));
        category.setMaxWidth(Double.MAX_VALUE);
        subject.setMaxWidth(Double.MAX_VALUE);
        AccessibleUi.apply(root);
        return root;
    }
}
