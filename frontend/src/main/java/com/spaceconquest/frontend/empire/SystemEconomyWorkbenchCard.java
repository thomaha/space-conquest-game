package com.spaceconquest.frontend.empire;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetSystemEconomyBudgetCommand;
import com.spaceconquest.engine.economy.EducationStaffing;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.WorkforceSkillPolicy;
import com.spaceconquest.frontend.AccessibleUi;
import com.spaceconquest.frontend.LocalizationCatalog;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import java.util.Locale;
import java.text.NumberFormat;
import java.text.ParsePosition;

public class SystemEconomyWorkbenchCard {
    public static VBox createCard(
            SystemEconomyReport report,
            VBox overviewContainer,
            VBox breakdownContainer,
            VBox ledgerContainer,
            Runnable refreshImperialSummary,
            EmpireView parent
    ) {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14));
        box.setStyle("-fx-background-color: rgba(25, 45, 80, 0.8); -fx-background-radius: 8; " +
                "-fx-border-color: #3498db; -fx-border-width: 1.5; -fx-border-radius: 8;");

        Text title = new Text(LocalizationCatalog.text("ui.economy.workbench.title"));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 15));

        Text desc = new Text(LocalizationCatalog.text("ui.economy.workbench.description"));
        desc.setFill(Color.LIGHTCYAN);
        desc.setFont(Font.font("Verdana", 11));

        SystemEconomy economy = report.economy();

        FlowPane budgetRow = new FlowPane(Orientation.HORIZONTAL, 8, 8);
        budgetRow.setAlignment(Pos.CENTER_LEFT);

        Label budgetLbl = new Label(LocalizationCatalog.text("ui.economy.workbench.total_budget"));
        budgetLbl.setTextFill(Color.WHITE);
        budgetLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        budgetLbl.setWrapText(true);
        budgetLbl.setMaxWidth(260);

        double currentBudget = economy.budgetAtPopulation(report.systemPopulation());
        TextField budgetField = new TextField(formatCredits(currentBudget));
        budgetField.setPrefWidth(120);
        budgetField.setStyle("-fx-font-family: 'Verdana'; -fx-font-weight: bold; -fx-font-size: 12px;");

        Button standardBtn = createRateButton(LocalizationCatalog.text("ui.economy.workbench.budget_current"), budgetField, currentBudget);
        Button doubleBtn = createRateButton(LocalizationCatalog.text("ui.economy.workbench.budget_double"), budgetField, currentBudget * 2);
        Button halfBtn = createRateButton(LocalizationCatalog.text("ui.economy.workbench.budget_half"), budgetField, currentBudget / 2);

        budgetRow.getChildren().addAll(budgetLbl, budgetField, standardBtn, doubleBtn, halfBtn);

        GridPane slidersGrid = new GridPane();
        slidersGrid.setHgap(16);
        slidersGrid.setVgap(10);
        slidersGrid.setMaxWidth(Double.MAX_VALUE);
        slidersGrid.setPadding(new Insets(6, 0, 6, 0));
        for (double width : new double[]{40, 36, 24}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(width);
            column.setHgrow(Priority.ALWAYS);
            slidersGrid.getColumnConstraints().add(column);
        }

        Slider eduSlider = createSectorSlider(economy.educationAllocation() * 100.0);
        Label eduValLbl = createPercentLabel(economy.educationAllocation() * 100.0);
        addSliderRow(slidersGrid, 0, LocalizationCatalog.text("ui.economy.workbench.education"), eduSlider, eduValLbl, Color.LIGHTSKYBLUE);

        Slider lawSlider = createSectorSlider(economy.lawAndOrderAllocation() * 100.0);
        Label lawValLbl = createPercentLabel(economy.lawAndOrderAllocation() * 100.0);
        addSliderRow(slidersGrid, 1, LocalizationCatalog.text("ui.economy.workbench.law"), lawSlider, lawValLbl, Color.LIGHTGOLDENRODYELLOW);

        Slider healthSlider = createSectorSlider(economy.healthAndWelfareAllocation() * 100.0);
        Label healthValLbl = createPercentLabel(economy.healthAndWelfareAllocation() * 100.0);
        addSliderRow(slidersGrid, 2, LocalizationCatalog.text("ui.economy.workbench.health"), healthSlider, healthValLbl, Color.LIGHTGREEN);

        Slider infraSlider = createSectorSlider(economy.infrastructureAllocation() * 100.0);
        Label infraValLbl = createPercentLabel(economy.infrastructureAllocation() * 100.0);
        addSliderRow(slidersGrid, 3, LocalizationCatalog.text("ui.economy.workbench.infrastructure"), infraSlider, infraValLbl, Color.ORANGE);

        Slider militiaSlider = createSectorSlider(economy.planetaryMilitiasAllocation() * 100.0);
        Label militiaValLbl = createPercentLabel(economy.planetaryMilitiasAllocation() * 100.0);
        addSliderRow(slidersGrid, 4, LocalizationCatalog.text("ui.economy.workbench.militia"), militiaSlider, militiaValLbl, Color.TOMATO);

        Slider taxSlider = createSectorSlider(economy.taxRate() * 100.0);
        taxSlider.setMax(50.0);
        Label taxValLbl = createPercentLabel(economy.taxRate() * 100.0);
        taxValLbl.setTextFill(Color.GOLD);
        addSliderRow(slidersGrid, 5, LocalizationCatalog.text("ui.economy.workbench.tax"), taxSlider, taxValLbl, Color.GOLD);

        Slider contributionSlider = new Slider(-100, 100, economy.empireContributionRate() * 100.0);
        contributionSlider.setMaxWidth(Double.MAX_VALUE);
        contributionSlider.setMinWidth(0);
        contributionSlider.setShowTickMarks(true);
        contributionSlider.setMajorTickUnit(50);
        contributionSlider.setBlockIncrement(5);
        Label contributionValLbl = createPercentLabel(economy.empireContributionRate() * 100.0);
        addSliderRow(slidersGrid, 6, LocalizationCatalog.text("ui.economy.workbench.empire_transfer"),
                contributionSlider, contributionValLbl, Color.AQUA);

        FlowPane statusRow = new FlowPane(Orientation.HORIZONTAL, 12, 8);
        statusRow.setAlignment(Pos.CENTER_LEFT);

        Label sumLbl = new Label();
        sumLbl.setTextFill(Color.LIGHTGREEN);
        sumLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        Label balancePreviewLbl = new Label(LocalizationCatalog.format("ui.economy.workbench.projected_balance",
                signed(report.netSystemBalance())));
        balancePreviewLbl.setWrapText(true);
        balancePreviewLbl.setTextFill(report.netSystemBalance() >= 0 ? Color.LIGHTGREEN : Color.LIGHTCORAL);
        balancePreviewLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        statusRow.getChildren().addAll(sumLbl, balancePreviewLbl);
        double lastTransfer = parent.getPlanetaryBalanceSheets().stream()
                .filter(sheet -> report.systemId().equals(sheet.systemId()) && report.empireId().equals(sheet.empireId()))
                .mapToDouble(sheet -> sheet.empireTransferCredits()).sum();
        Label settledTransferLbl = new Label(LocalizationCatalog.format("ui.economy.workbench.last_transfer", signed(lastTransfer)));
        settledTransferLbl.setTextFill(Color.LIGHTCYAN);
        if (report.fromBalanceSheets()) statusRow.getChildren().add(settledTransferLbl);

        FlowPane presetsRow = new FlowPane(Orientation.HORIZONTAL, 8, 8);
        presetsRow.setAlignment(Pos.CENTER_LEFT);
        Label presetTitle = new Label(LocalizationCatalog.text("ui.economy.workbench.presets"));
        presetTitle.setTextFill(Color.LIGHTGRAY);
        presetTitle.setFont(Font.font("Verdana", 10));

        Button balancedPreset = createPresetButton(LocalizationCatalog.text("ui.economy.workbench.preset_balanced"), eduSlider, lawSlider, healthSlider, infraSlider, militiaSlider, 20, 20, 20, 20, 20);
        Button industrialPreset = createPresetButton(LocalizationCatalog.text("ui.economy.workbench.preset_industry"), eduSlider, lawSlider, healthSlider, infraSlider, militiaSlider, 10, 15, 15, 40, 20);
        Button securityPreset = createPresetButton(LocalizationCatalog.text("ui.economy.workbench.preset_security"), eduSlider, lawSlider, healthSlider, infraSlider, militiaSlider, 10, 35, 10, 10, 35);
        Button welfarePreset = createPresetButton(LocalizationCatalog.text("ui.economy.workbench.preset_welfare"), eduSlider, lawSlider, healthSlider, infraSlider, militiaSlider, 25, 10, 35, 20, 10);
        Button maxTaxPreset = new Button(LocalizationCatalog.text("ui.economy.workbench.preset_tax"));
        maxTaxPreset.setFont(Font.font("Verdana", 10));
        maxTaxPreset.setOnAction(e -> taxSlider.setValue(10.0));

        presetsRow.getChildren().addAll(presetTitle, balancedPreset, industrialPreset, securityPreset, welfarePreset, maxTaxPreset);

        FlowPane actionRow = new FlowPane(Orientation.HORIZONTAL, 12, 8);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        Button applyBtn = new Button(LocalizationCatalog.text("ui.economy.workbench.stage_policy"));
        applyBtn.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-font-weight: bold; " +
                "-fx-padding: 8 16 8 16; -fx-background-radius: 4; -fx-cursor: hand;");
        applyBtn.setCursor(javafx.scene.Cursor.HAND);

        Label feedback = new Label(LocalizationCatalog.text("ui.economy.workbench.ready"));
        feedback.setWrapText(true);
        feedback.setMaxWidth(Double.MAX_VALUE);
        feedback.setTextFill(Color.LIGHTCYAN);
        feedback.setFont(Font.font("Verdana", 11));

        actionRow.getChildren().addAll(applyBtn, feedback);

        Runnable updateCalculations = () -> updateCalculations(
                report, budgetField, eduSlider, lawSlider, healthSlider, infraSlider, militiaSlider, taxSlider,
                contributionSlider, eduValLbl, lawValLbl, healthValLbl, infraValLbl, militiaValLbl,
                taxValLbl, contributionValLbl, sumLbl, balancePreviewLbl
        );

        eduSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        lawSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        healthSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        infraSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        militiaSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        taxSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        contributionSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        budgetField.textProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        updateCalculations.run();

        applyBtn.setOnAction(e -> {
            try {
                double bVal = parseCredits(budgetField.getText());
                if (!Double.isFinite(bVal) || bVal < 0.0) {
                    feedback.setText(LocalizationCatalog.text("ui.economy.workbench.invalid_budget"));
                    feedback.setTextFill(Color.LIGHTCORAL);
                    return;
                }
                double eVal = eduSlider.getValue() / 100.0;
                double lVal = lawSlider.getValue() / 100.0;
                double hVal = healthSlider.getValue() / 100.0;
                double iVal = infraSlider.getValue() / 100.0;
                double mVal = militiaSlider.getValue() / 100.0;
                double tVal = taxSlider.getValue() / 100.0;
                double cVal = contributionSlider.getValue() / 100.0;

                SetSystemEconomyBudgetCommand cmd = new SetSystemEconomyBudgetCommand(
                        parent.getPlayerEmpireId(), report.systemId(), eVal, lVal, hVal, iVal, mVal, bVal, tVal, cVal
                );

                HumanController controller = parent.getHumanController();
                if (controller != null) {
                    controller.stageCommand(cmd);
                    feedback.setText(LocalizationCatalog.text("ui.economy.workbench.queued"));
                    feedback.setTextFill(Color.LIGHTGREEN);
                } else {
                    feedback.setText(LocalizationCatalog.text("ui.economy.workbench.no_controller"));
                    feedback.setTextFill(Color.LIGHTCORAL);
                }

            } catch (NumberFormatException ex) {
                feedback.setText(LocalizationCatalog.text("ui.economy.workbench.invalid_number"));
                feedback.setTextFill(Color.LIGHTCORAL);
            }
        });

        var snapshot = parent.getLatestGameState();
        var staffing = EducationStaffing.fromSnapshot(snapshot, economy);
        var educationFunding = snapshot == null ? null : WorkforceSkillPolicy.educationFunding(snapshot, economy);
        box.getChildren().addAll(title, desc, budgetRow, slidersGrid, educationStaffing(staffing, educationFunding), statusRow, presetsRow, actionRow);
        return box;
    }

    private static VBox educationStaffing(EducationStaffing staffing, WorkforceSkillPolicy.EducationFunding funding) {
        var teachers = educationStaffingRow("ui.economy.workbench.teachers", staffing.funded().teachers(),
                staffing.paid().teachers(), staffing.payrollRecorded());
        var scientists = educationStaffingRow("ui.economy.workbench.scientists", staffing.funded().scientists(),
                staffing.paid().scientists(), staffing.payrollRecorded());
        var timing = new Label(LocalizationCatalog.text("ui.economy.workbench.education_hiring_timing"));
        timing.setWrapText(true);
        var section = new VBox(4, teachers, scientists, timing);
        if (staffing.payrollRecorded()) {
            var openings = staffing.nextReviewOpenings();
            if (openings.teachers() > 0 || openings.scientists() > 0) {
                var forecast = new Label(LocalizationCatalog.format("ui.economy.workbench.education_next_review",
                        openings.teachers(), openings.scientists()));
                forecast.setWrapText(true);
                section.getChildren().add(forecast);
            }
        }
        section.setId("system-education-staffing");
        if (funding != null && funding.requiredCredits() > 0) {
            var resources = new Label(LocalizationCatalog.format("ui.economy.workbench.education_funding_coverage",
                    funding.allocatedCredits(), funding.requiredCredits(), funding.coverage()));
            resources.setWrapText(true);
            section.getChildren().addFirst(resources);
        }
        section.setMinWidth(0);
        AccessibleUi.apply(section);
        return section;
    }

    private static Label educationStaffingRow(String nameField, long funded, long paid, boolean recorded) {
        String name = LocalizationCatalog.text(nameField);
        String text = recorded
                ? LocalizationCatalog.format("ui.economy.workbench.education_staffing", name, paid, funded, Math.max(0, funded - paid))
                : LocalizationCatalog.format("ui.economy.workbench.education_staffing_unrecorded", name, funded);
        var label = new Label(text);
        label.setWrapText(true);
        return label;
    }

    private static void updateCalculations(
            SystemEconomyReport report,
            TextField budgetField,
            Slider eduSlider, Slider lawSlider, Slider healthSlider, Slider infraSlider, Slider militiaSlider,
            Slider taxSlider, Slider contributionSlider,
            Label eduValLbl, Label lawValLbl, Label healthValLbl, Label infraValLbl, Label militiaValLbl,
            Label taxValLbl, Label contributionValLbl,
            Label sumLbl, Label balancePreviewLbl
    ) {
        double sum = eduSlider.getValue() + lawSlider.getValue() + healthSlider.getValue() + infraSlider.getValue() + militiaSlider.getValue();
        sumLbl.setText(LocalizationCatalog.format("ui.economy.workbench.total_allocation",
                String.format(Locale.getDefault(), "%.1f", sum), LocalizationCatalog.text(
                        Math.abs(sum - 100.0) < 0.1 ? "ui.economy.workbench.allocation_balanced"
                                : "ui.economy.workbench.allocation_normalized")));
        sumLbl.setTextFill(Math.abs(sum - 100.0) < 0.1 ? Color.LIGHTGREEN : Color.GOLD);

        double budget = 0;
        try {
            budget = parseCredits(budgetField.getText());
        } catch (Exception ignored) {}
        budget = Double.isFinite(budget) ? Math.max(0.0, budget) : 0.0;

        setAllocationReadout(eduValLbl, eduSlider.getValue(), sum, budget);
        setAllocationReadout(lawValLbl, lawSlider.getValue(), sum, budget);
        setAllocationReadout(healthValLbl, healthSlider.getValue(), sum, budget);
        setAllocationReadout(infraValLbl, infraSlider.getValue(), sum, budget);
        setAllocationReadout(militiaValLbl, militiaSlider.getValue(), sum, budget);
        contributionValLbl.setText(LocalizationCatalog.format("ui.economy.workbench.contribution_readout",
                String.format(Locale.getDefault(), "%+.1f", contributionSlider.getValue()),
                signed(budget * contributionSlider.getValue() / 100.0)));

        taxValLbl.setText(LocalizationCatalog.format("ui.economy.workbench.proposed_tax",
                String.format(Locale.getDefault(), "%.1f", taxSlider.getValue())));
        balancePreviewLbl.setText(report.fromBalanceSheets()
                ? LocalizationCatalog.format("ui.economy.workbench.last_balance", signed(report.netSystemBalance()))
                : LocalizationCatalog.text("ui.economy.workbench.no_balance"));
    }

    private static void setAllocationReadout(Label label, double percentage, double totalPercentage, double budget) {
        double share = totalPercentage > 0.0 ? percentage / totalPercentage : 0.20;
        double effectivePercentage = share * 100.0;
        label.setText(Math.abs(percentage - effectivePercentage) < 0.1
                ? LocalizationCatalog.format("ui.economy.workbench.allocation_readout",
                String.format(Locale.getDefault(), "%.1f", percentage), formatCredits(budget * share))
                : LocalizationCatalog.format("ui.economy.workbench.normalized_readout",
                String.format(Locale.getDefault(), "%.1f", percentage), String.format(Locale.getDefault(), "%.1f", effectivePercentage),
                formatCredits(budget * share)));
    }

    public static Slider createSectorSlider(double initialVal) {
        Slider slider = new Slider(0, 100, initialVal);
        slider.setMaxWidth(Double.MAX_VALUE);
        slider.setMinWidth(0);
        slider.setShowTickLabels(false);
        slider.setShowTickMarks(true);
        slider.setMajorTickUnit(25);
        slider.setMinorTickCount(4);
        slider.setBlockIncrement(5);
        slider.setCursor(javafx.scene.Cursor.HAND);
        return slider;
    }

    public static Label createPercentLabel(double val) {
        Label lbl = new Label(LocalizationCatalog.format("ui.economy.workbench.percent_label",
                String.format(Locale.getDefault(), "%.1f", val)));
        lbl.setTextFill(Color.GOLD);
        lbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        lbl.setMinWidth(0);
        lbl.setMaxWidth(Double.MAX_VALUE);
        lbl.setWrapText(true);
        return lbl;
    }

    public static void addSliderRow(GridPane grid, int row, String name, Slider slider, Label valLbl, Color labelColor) {
        Label nameLbl = new Label(name);
        nameLbl.setTextFill(labelColor);
        nameLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
        nameLbl.setMinWidth(0);
        nameLbl.setMaxWidth(Double.MAX_VALUE);
        nameLbl.setWrapText(true);

        grid.add(nameLbl, 0, row);
        grid.add(slider, 1, row);
        grid.add(valLbl, 2, row);
        GridPane.setHgrow(slider, Priority.ALWAYS);
    }

    public static Button createRateButton(String title, TextField budgetField, double value) {
        Button btn = new Button(title);
        btn.setFont(Font.font("Verdana", 10));
        btn.setCursor(javafx.scene.Cursor.HAND);
        btn.setStyle("-fx-background-color: #34495e; -fx-text-fill: white; -fx-padding: 3 8 3 8; -fx-background-radius: 4;");
        btn.setOnAction(e -> budgetField.setText(formatCredits(value)));
        return btn;
    }

    static String formatCredits(double value) {
        double magnitude = Math.abs(value);
        String pattern = magnitude < 0.01 ? "%.6f" : magnitude < 1.0 ? "%.4f"
                : magnitude < 1000.0 ? "%.2f" : "%,.0f";
        return String.format(Locale.getDefault(), pattern, value);
    }

    static double parseCredits(String value) {
        String input = value == null ? "" : value.trim();
        ParsePosition position = new ParsePosition(0);
        Number parsed = NumberFormat.getNumberInstance(Locale.getDefault()).parse(input, position);
        if (parsed == null || position.getIndex() != input.length()) throw new NumberFormatException(input);
        return parsed.doubleValue();
    }

    private static String signed(double value) {
        return (value < 0 ? "-" : "+") + formatCredits(Math.abs(value));
    }

    public static Button createPresetButton(String title, Slider s1, Slider s2, Slider s3, Slider s4, Slider s5,
                                            double v1, double v2, double v3, double v4, double v5) {
        Button btn = new Button(title);
        btn.setFont(Font.font("Verdana", 10));
        btn.setCursor(javafx.scene.Cursor.HAND);
        btn.setStyle("-fx-background-color: rgba(40, 60, 95, 0.8); -fx-text-fill: #dfe6e9; -fx-padding: 3 8 3 8; " +
                "-fx-background-radius: 4; -fx-border-color: #3498db; -fx-border-width: 1; -fx-border-radius: 4;");
        btn.setOnAction(e -> {
            s1.setValue(v1);
            s2.setValue(v2);
            s3.setValue(v3);
            s4.setValue(v4);
            s5.setValue(v5);
        });
        return btn;
    }
}
