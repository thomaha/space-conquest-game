package com.spaceconquest.frontend;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ChoiceBox;

import java.util.HashMap;
import java.util.Map;

/** Keeps in-progress player edits when tick refreshes replace a view's node tree. */
public final class ControlStateMemory {
    private final Map<Object, Map<String, Object>> valuesByView = new HashMap<>();

    public void remember(Object viewKey, Parent root) {
        Map<String, Object> values = new HashMap<>();
        capture(root, "root", values);
        valuesByView.put(viewKey, values);
    }

    public void restore(Object viewKey, Parent root) {
        Map<String, Object> values = valuesByView.get(viewKey);
        if (values == null) return;
        Platform.runLater(() -> restoreTree(root, "root", values));
    }

    private void capture(Node node, String path, Map<String, Object> values) {
        String key = key(node, path);
        if (node instanceof TextField field) values.put(key, field.getText());
        else if (node instanceof TextArea area) values.put(key, area.getText());
        else if (node instanceof Slider slider) values.put(key, slider.getValue());
        else if (node instanceof Spinner<?> spinner) values.put(key, spinner.getValue());
        else if (node instanceof ComboBox<?> combo) values.put(key, combo.getValue());
        else if (node instanceof ChoiceBox<?> choice) values.put(key, choice.getValue());
        else if (node instanceof CheckBox checkBox) values.put(key, checkBox.isSelected());
        else if (node instanceof ToggleButton toggle) values.put(key, toggle.isSelected());
        else if (node instanceof ListView<?> list) values.put(key, list.getSelectionModel().getSelectedIndex());
        if (node instanceof Parent parent) {
            for (int i = 0; i < parent.getChildrenUnmodifiable().size(); i++)
                capture(parent.getChildrenUnmodifiable().get(i), path + "/" + i, values);
        }
    }

    private void restoreTree(Node node, String path, Map<String, Object> values) {
        String key = key(node, path);
        Object value = values.get(key);
        if (value != null) restoreNode(node, value);
        if (node instanceof Parent parent) {
            for (int i = 0; i < parent.getChildrenUnmodifiable().size(); i++)
                restoreTree(parent.getChildrenUnmodifiable().get(i), path + "/" + i, values);
        }
    }

    private String key(Node node, String path) {
        return node.getId() == null || node.getId().isBlank()
                ? path + ":" + node.getClass().getName() : "id:" + node.getId();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void restoreNode(Node node, Object value) {
        if (node instanceof TextField field && value instanceof String text) field.setText(text);
        else if (node instanceof TextArea area && value instanceof String text) area.setText(text);
        else if (node instanceof Slider slider && value instanceof Number number)
            slider.setValue(Math.clamp(number.doubleValue(), slider.getMin(), slider.getMax()));
        else if (node instanceof Spinner spinner && spinner.getValueFactory() != null) {
            try { spinner.getValueFactory().setValue(value); } catch (RuntimeException ignored) { }
        } else if (node instanceof ComboBox combo && (value == null || combo.getItems().contains(value))) combo.setValue(value);
        else if (node instanceof ChoiceBox choice && (value == null || choice.getItems().contains(value))) choice.setValue(value);
        else if (node instanceof CheckBox checkBox && value instanceof Boolean selected) checkBox.setSelected(selected);
        else if (node instanceof ToggleButton toggle && value instanceof Boolean selected) toggle.setSelected(selected);
        else if (node instanceof ListView list && value instanceof Integer selected && selected >= 0
                && selected < list.getItems().size()) list.getSelectionModel().select(selected);
    }
}
