package com.spaceconquest.frontend.empire;

import com.spaceconquest.control.command.SetEmpirePolicyCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.EmpirePolicyCatalog;
import com.spaceconquest.frontend.LocalizationCatalog;
import javafx.geometry.Insets;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/** Empire-wide policy controls backed only by the current game snapshot. */
public final class PoliciesTab {
    private final EmpireView parent;

    public PoliciesTab(EmpireView parent) { this.parent = parent; }

    public VBox buildPoliciesTabContent() {
        VBox content = new VBox(14);
        content.setPadding(new Insets(6));
        Label introduction = new Label(LocalizationCatalog.text("ui.empire.policies.introduction"));
        introduction.setTextFill(Color.LIGHTCYAN);
        introduction.setWrapText(true);
        introduction.setMaxWidth(Double.MAX_VALUE);
        content.getChildren().add(introduction);
        GameState state = parent.getLatestGameState();
        String empireId = parent.getPlayerEmpireId();
        if (state == null || state.empires().stream().noneMatch(empire -> empire.id().equals(empireId))) {
            content.getChildren().add(new Label(LocalizationCatalog.text("ui.empire.policies.no_empire")));
        } else {
            EmpirePolicyCatalog.all().forEach(policy -> content.getChildren().add(policyCard(state, empireId, policy)));
        }
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        VBox wrapper = new VBox(scroll);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        com.spaceconquest.frontend.AccessibleUi.apply(wrapper);
        return wrapper;
    }

    private VBox policyCard(GameState state, String empireId, EmpirePolicyCatalog.Definition policy) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(14));
        card.setStyle("-fx-background-color: rgba(20, 35, 65, 0.72); -fx-background-radius: 8; "
                + "-fx-border-color: rgba(120, 170, 255, 0.45); -fx-border-width: 1; -fx-border-radius: 8;");
        Text title = new Text(LocalizationCatalog.text(policy.nameFieldId()));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        Label description = new Label(LocalizationCatalog.text(policy.descriptionFieldId()));
        description.setTextFill(Color.GAINSBORO);
        description.setWrapText(true);
        ComboBox<EmpirePolicyCatalog.Option> options = new ComboBox<>();
        options.getItems().setAll(policy.options());
        options.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(EmpirePolicyCatalog.Option option) {
                return option == null ? "" : LocalizationCatalog.text(option.nameFieldId());
            }
            @Override public EmpirePolicyCatalog.Option fromString(String value) { return null; }
        });
        String selectedId = EmpirePolicyCatalog.selectedOption(state, empireId, policy.id());
        options.setValue(policy.options().stream().filter(option -> option.id().equals(selectedId)).findFirst().orElse(null));
        Label optionDescription = new Label(options.getValue() == null ? ""
                : LocalizationCatalog.text(options.getValue().descriptionFieldId()));
        options.setAccessibleText(LocalizationCatalog.text(policy.nameFieldId()));
        options.setAccessibleHelp(optionDescription.getText());
        optionDescription.setTextFill(Color.LIGHTGRAY);
        optionDescription.setWrapText(true);
        options.setOnAction(event -> {
            EmpirePolicyCatalog.Option selected = options.getValue();
            if (selected == null || parent.getHumanController() == null) return;
            parent.getHumanController().stageCommand(new SetEmpirePolicyCommand(empireId, policy.id(), selected.id()));
            optionDescription.setText(LocalizationCatalog.text(selected.descriptionFieldId()));
            options.setAccessibleHelp(optionDescription.getText());
            parent.setFeedback(LocalizationCatalog.text("ui.empire.policies.queued"), true);
        });
        card.getChildren().addAll(title, description, options, optionDescription);
        return card;
    }
}
