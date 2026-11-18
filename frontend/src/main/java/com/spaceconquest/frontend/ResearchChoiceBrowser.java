package com.spaceconquest.frontend;

import com.spaceconquest.engine.Technology;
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
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** Filters already eligible choices without changing staged allocations or game state. */
final class ResearchChoiceBrowser {
    record Choice(String name, String description, Supplier<Node> card, boolean application, String group, boolean refinement) {
        Choice(String name, String description, Supplier<Node> card, boolean application, String group) {
            this(name, description, card, application, group, false);
        }
        boolean inCategory(String category) {
            return switch (category) {
                case "refinement" -> refinement;
                case "application" -> application && !refinement;
                case "foundational" -> !application;
                default -> !refinement;
            };
        }
    }
    private static final int PAGE_SIZE = 20;
    private static final java.util.Properties GROUPS = loadGroups();
    private ResearchChoiceBrowser() {}

    static String group(String technologyId, String targetId) {
        return GROUPS.getProperty(targetId, GROUPS.getProperty(technologyId, "other"));
    }

    static String baselineApplicationNames(Technology technology) {
        return technology.baselineApplications().stream().map(TechnologyDisplayNames::application)
                .collect(java.util.stream.Collectors.joining(", "));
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
                       String previousSubject, Consumer<String> rememberSubject,
                       int previousPage, IntConsumer rememberPage) {
        var collator = Collator.getInstance(Locale.getDefault());
        var orderedChoices = choices.stream()
                .sorted(Comparator.comparing((Choice choice) -> groupName(choice.group()), collator)
                        .thenComparing(Choice::group)
                        .thenComparing(Choice::name, collator))
                .toList();
        var category = new ComboBox<String>();
        category.setId("research-choice-category");
        category.getItems().setAll("all", "foundational", "application", "refinement");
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
        var pages = new Pages(previousPage, rememberPage, count);
        var cards = new java.util.IdentityHashMap<Choice, Node>();
        var rows = new VBox(8);
        Runnable filter = () -> {
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            var categoryChoices = orderedChoices.stream().filter(choice -> choice.inCategory(category.getValue())).toList();
            var matches = categoryChoices.stream()
                    .filter(choice -> "all".equals(subject.getValue()) || choice.group().equals(subject.getValue()))
                    .filter(choice ->
                    (choice.name() + " " + choice.description()).toLowerCase(Locale.ROOT).contains(query)).toList();
            rows.getChildren().setAll(pageRows(pages.slice(matches, categoryChoices.size()), cards));
            if (matches.isEmpty()) {
                var empty = new Label(LocalizationCatalog.text(categoryChoices.isEmpty()
                        ? "ui.technology.no_selectable_research" : "ui.technology.search_empty"));
                empty.setWrapText(true);
                rows.getChildren().add(empty);
            }
            remember.accept(search.getText());
            rememberCategory.accept(category.getValue());
            rememberSubject.accept(subject.getValue());
        };
        Runnable resetPage = () -> { pages.index = 0; filter.run(); };
        search.textProperty().addListener((observable, oldValue, value) -> resetPage.run());
        category.valueProperty().addListener((observable, oldValue, value) -> resetPage.run());
        subject.valueProperty().addListener((observable, oldValue, value) -> resetPage.run());
        var reset = new Button(LocalizationCatalog.text("ui.technology.reset_filters"));
        reset.setOnAction(event -> { category.setValue("all"); subject.setValue("all"); search.clear(); });
        pages.previous.setOnAction(event -> { pages.index--; filter.run(); });
        pages.next.setOnAction(event -> { pages.index++; filter.run(); });
        filter.run();
        var root = new VBox(8, new FlowPane(8, 8, subject, category, reset), search, count, pages.controls, rows);
        root.setMinWidth(0);
        search.setMaxWidth(Double.MAX_VALUE);
        search.prefWidthProperty().bind(javafx.beans.binding.Bindings.max(120, root.widthProperty().subtract(16)));
        category.setMaxWidth(Double.MAX_VALUE);
        subject.setMaxWidth(Double.MAX_VALUE);
        AccessibleUi.apply(root);
        return root;
    }

    private static List<Node> pageRows(List<Choice> choices, java.util.Map<Choice, Node> cards) {
        var rows = new java.util.ArrayList<Node>();
        String previousGroup = null;
        for (var choice : choices) {
            if (!choice.group().equals(previousGroup)) {
                var heading = new Label(groupName(choice.group()));
                heading.setId("research-group-" + choice.group());
                heading.setFont(javafx.scene.text.Font.font(heading.getFont().getFamily(),
                        javafx.scene.text.FontWeight.BOLD, heading.getFont().getSize()));
                rows.add(heading);
                previousGroup = choice.group();
            }
            rows.add(cards.computeIfAbsent(choice, item -> item.card().get()));
        }
        return rows;
    }

    private static final class Pages {
        final Button previous = new Button(LocalizationCatalog.text("ui.technology.previous_page"));
        final Button next = new Button(LocalizationCatalog.text("ui.technology.next_page"));
        final Label position = new Label();
        final FlowPane controls = new FlowPane(8, 8, previous, position, next);
        final IntConsumer remember;
        final Label count;
        int index;

        Pages(int index, IntConsumer remember, Label count) {
            this.index = index;
            this.remember = remember;
            this.count = count;
        }

        List<Choice> slice(List<Choice> matches, int total) {
            int pageCount = Math.max(1, Math.ceilDiv(matches.size(), PAGE_SIZE));
            index = Math.clamp(index, 0, pageCount - 1);
            remember.accept(index);
            position.setText(LocalizationCatalog.format("ui.technology.page_position", index + 1, pageCount));
            controls.setVisible(pageCount > 1);
            controls.setManaged(pageCount > 1);
            previous.setDisable(index == 0);
            next.setDisable(index + 1 == pageCount);
            int start = index * PAGE_SIZE;
            int end = Math.min(start + PAGE_SIZE, matches.size());
            count.setText(pageCount == 1
                    ? LocalizationCatalog.format("ui.technology.search_count", matches.size(), total)
                    : LocalizationCatalog.format("ui.technology.page_range", start + 1, end, matches.size(), total));
            return matches.subList(start, end);
        }
    }
}
