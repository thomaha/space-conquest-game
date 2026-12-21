package com.spaceconquest.frontend.empire;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetSystemEconomyBudgetCommand;
import com.spaceconquest.control.command.SetSystemServiceFundingPolicyCommand;
import com.spaceconquest.control.command.SetSystemPublicTransportShareCommand;
import com.spaceconquest.control.command.SetSystemTransportBiofuelShareCommand;
import com.spaceconquest.engine.economy.EducationStaffing;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.PersonalIncomeTax;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.WorkforceSkillPolicy;
import com.spaceconquest.engine.economy.PublicSectorBudgetRequirements;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.frontend.AccessibleUi;
import com.spaceconquest.frontend.LocalizationCatalog;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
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
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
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
        long supportPopulation = parent.getLatestGameState() == null ? report.systemPopulation()
                : com.spaceconquest.engine.economy.SystemEconomyPopulation.count(
                parent.getLatestGameState(), report.systemId());
        var serviceSupportCosts = PublicSectorBudgetRequirements.serviceSupportRequirements(supportPopulation);

        FlowPane budgetRow = new FlowPane(Orientation.HORIZONTAL, 8, 8);
        budgetRow.setAlignment(Pos.CENTER_LEFT);

        Label budgetLbl = new Label(LocalizationCatalog.text("ui.economy.workbench.total_budget"));
        budgetLbl.setTextFill(Color.WHITE);
        budgetLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        budgetLbl.setWrapText(true);
        budgetLbl.setMaxWidth(260);

        double currentBudget = parent.getLatestGameState() == null
                ? economy.budgetAtPopulation(report.systemPopulation()) : economy.budget(parent.getLatestGameState());
        TextField budgetField = new TextField(formatCredits(currentBudget));
        budgetField.setPrefWidth(120);
        budgetField.setEditable(false);
        budgetField.setStyle("-fx-font-family: 'Verdana'; -fx-font-weight: bold; -fx-font-size: 12px;");

        budgetRow.getChildren().addAll(budgetLbl, budgetField);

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
        addSectorHelp(eduSlider, eduValLbl, "ui.economy.workbench.help.education",
                serviceSupportCosts.get("education"));
        addSliderRow(slidersGrid, 0, LocalizationCatalog.text("ui.economy.workbench.education"), eduSlider, eduValLbl, Color.LIGHTSKYBLUE);

        Slider lawSlider = createSectorSlider(economy.lawAndOrderAllocation() * 100.0);
        Label lawValLbl = createPercentLabel(economy.lawAndOrderAllocation() * 100.0);
        addSectorHelp(lawSlider, lawValLbl, "ui.economy.workbench.help.law", serviceSupportCosts.get("law"));
        addSliderRow(slidersGrid, 1, LocalizationCatalog.text("ui.economy.workbench.law"), lawSlider, lawValLbl, Color.LIGHTGOLDENRODYELLOW);

        Slider healthSlider = createSectorSlider(economy.healthAndWelfareAllocation() * 100.0);
        Label healthValLbl = createPercentLabel(economy.healthAndWelfareAllocation() * 100.0);
        addSectorHelp(healthSlider, healthValLbl, "ui.economy.workbench.help.health",
                serviceSupportCosts.get("health"));
        addSliderRow(slidersGrid, 2, LocalizationCatalog.text("ui.economy.workbench.health"), healthSlider, healthValLbl, Color.LIGHTGREEN);

        Slider welfareSlider = createSectorSlider(economy.welfareAllocation() * 100.0);
        Label welfareValLbl = createPercentLabel(economy.welfareAllocation() * 100.0);
        addSectorHelp(welfareSlider, welfareValLbl, "ui.economy.workbench.help.welfare", 0.0);
        addSliderRow(slidersGrid, 3, LocalizationCatalog.text("ui.economy.workbench.welfare"), welfareSlider, welfareValLbl, Color.HOTPINK);

        Slider servicesSlider = createSectorSlider(economy.publicServicesAllocation() * 100.0);
        Label servicesValLbl = createPercentLabel(economy.publicServicesAllocation() * 100.0);
        addSectorHelp(servicesSlider, servicesValLbl, "ui.economy.workbench.help.public_services", 0.0);
        addSliderRow(slidersGrid, 4, LocalizationCatalog.text("ui.economy.workbench.public_services"),
                servicesSlider, servicesValLbl, Color.LIGHTCYAN);

        Slider infraSlider = createSectorSlider(economy.infrastructureAllocation() * 100.0);
        Label infraValLbl = createPercentLabel(economy.infrastructureAllocation() * 100.0);
        addSectorHelp(infraSlider, infraValLbl, "ui.economy.workbench.help.infrastructure",
                serviceSupportCosts.get("infrastructure"));
        addSliderRow(slidersGrid, 5, LocalizationCatalog.text("ui.economy.workbench.infrastructure"), infraSlider, infraValLbl, Color.ORANGE);

        Slider militiaSlider = createSectorSlider(economy.planetaryMilitiasAllocation() * 100.0);
        Label militiaValLbl = createPercentLabel(economy.planetaryMilitiasAllocation() * 100.0);
        addSectorHelp(militiaSlider, militiaValLbl, "ui.economy.workbench.help.militia",
                serviceSupportCosts.get("militia"));
        addSliderRow(slidersGrid, 6, LocalizationCatalog.text("ui.economy.workbench.militia"), militiaSlider, militiaValLbl, Color.TOMATO);

        Slider taxSlider = createSectorSlider(economy.taxRate() * 100.0);
        taxSlider.setMax(50.0);
        Label taxValLbl = createPercentLabel(economy.taxRate() * 100.0);
        taxValLbl.setTextFill(Color.GOLD);
        var incomeBands = com.spaceconquest.engine.economy.HouseholdIncomeStratumPolicy.load();
        addTaxBandHelp(taxSlider, LocalizationCatalog.format("ui.economy.workbench.tax_basic_help",
                formatCredits(incomeBands.basicMaximumIncomeCreditsPerResidentMonth())));
        addSliderRow(slidersGrid, 7, LocalizationCatalog.text("ui.economy.workbench.tax_basic"), taxSlider, taxValLbl, Color.GOLD);

        Slider middleTaxSlider = createSectorSlider(economy.middleTaxRate() * 100.0);
        middleTaxSlider.setMax(50.0);
        Label middleTaxValLbl = createPercentLabel(economy.middleTaxRate() * 100.0);
        addTaxBandHelp(middleTaxSlider, LocalizationCatalog.format("ui.economy.workbench.tax_middle_help",
                formatCredits(incomeBands.basicMaximumIncomeCreditsPerResidentMonth()),
                formatCredits(incomeBands.comfortableMaximumIncomeCreditsPerResidentMonth())));
        addSliderRow(slidersGrid, 8, LocalizationCatalog.text("ui.economy.workbench.tax_middle"),
                middleTaxSlider, middleTaxValLbl, Color.GOLD);

        Slider highTaxSlider = createSectorSlider(economy.highTaxRate() * 100.0);
        highTaxSlider.setMax(50.0);
        Label highTaxValLbl = createPercentLabel(economy.highTaxRate() * 100.0);
        addTaxBandHelp(highTaxSlider, LocalizationCatalog.format("ui.economy.workbench.tax_high_help",
                formatCredits(incomeBands.comfortableMaximumIncomeCreditsPerResidentMonth())));
        addSliderRow(slidersGrid, 9, LocalizationCatalog.text("ui.economy.workbench.tax_high"),
                highTaxSlider, highTaxValLbl, Color.GOLD);
        taxSlider.setMax(middleTaxSlider.getValue());
        middleTaxSlider.setMin(taxSlider.getValue());
        middleTaxSlider.setMax(highTaxSlider.getValue());
        highTaxSlider.setMin(middleTaxSlider.getValue());
        taxSlider.valueProperty().addListener((obs, oldValue, newValue) -> {
            middleTaxSlider.setMin(newValue.doubleValue());
            highTaxSlider.setMin(middleTaxSlider.getValue());
        });
        middleTaxSlider.valueProperty().addListener((obs, oldValue, newValue) -> {
            taxSlider.setMax(newValue.doubleValue());
            highTaxSlider.setMin(newValue.doubleValue());
        });
        highTaxSlider.valueProperty().addListener((obs, oldValue, newValue) ->
                middleTaxSlider.setMax(newValue.doubleValue()));

        Slider contributionSlider = new Slider(-100, 100, economy.empireContributionRate() * 100.0);
        contributionSlider.setMaxWidth(Double.MAX_VALUE);
        contributionSlider.setMinWidth(0);
        contributionSlider.setShowTickMarks(true);
        contributionSlider.setMajorTickUnit(50);
        contributionSlider.setBlockIncrement(5);
        Label contributionValLbl = createPercentLabel(economy.empireContributionRate() * 100.0);
        addSliderRow(slidersGrid, 10, LocalizationCatalog.text("ui.economy.workbench.empire_transfer"),
                contributionSlider, contributionValLbl, Color.AQUA);

        Slider householdServiceSlider = createSectorSlider(economy.householdServiceRequirementShare() * 100.0);
        Label serviceSplitLabel = createServiceSplitLabel(householdServiceSlider.getValue());
        addSliderRow(slidersGrid, 11, LocalizationCatalog.text("ui.economy.workbench.service_split"),
                householdServiceSlider, serviceSplitLabel, Color.LIGHTCYAN);
        householdServiceSlider.valueProperty().addListener((obs, oldValue, newValue) ->
                serviceSplitLabel.setText(serviceSplitText(newValue.doubleValue())));

        Slider transportShareSlider = createSectorSlider(economy.publicTransportShare() * 100.0);
        Label transportShareLabel = createPercentLabel(economy.publicTransportShare() * 100.0);
        Tooltip.install(transportShareSlider, sectorTooltip(LocalizationCatalog.text(
                "ui.economy.workbench.help.public_transport_share")));
        addSliderRow(slidersGrid, 12, LocalizationCatalog.text("ui.economy.workbench.public_transport_share"),
                transportShareSlider, transportShareLabel, Color.LIGHTBLUE);

        Slider biofuelShareSlider = createSectorSlider(economy.transportBiofuelShare() * 100.0);
        Label biofuelShareLabel = createPercentLabel(economy.transportBiofuelShare() * 100.0);
        Tooltip.install(biofuelShareSlider, sectorTooltip(LocalizationCatalog.text(
                "ui.economy.workbench.help.transport_biofuel_share")));
        addSliderRow(slidersGrid, 13, LocalizationCatalog.text("ui.economy.workbench.transport_biofuel_share"),
                biofuelShareSlider, biofuelShareLabel, Color.LIGHTGREEN);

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

        Label taxPreviewLbl = new Label();
        taxPreviewLbl.setWrapText(true);
        taxPreviewLbl.setTextFill(Color.LIGHTCYAN);
        taxPreviewLbl.setFont(Font.font("Verdana", 11));

        statusRow.getChildren().addAll(sumLbl, balancePreviewLbl, taxPreviewLbl);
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

        Button balancedPreset = createPresetButton(LocalizationCatalog.text("ui.economy.workbench.preset_balanced"), eduSlider, lawSlider, healthSlider, welfareSlider, servicesSlider, infraSlider, militiaSlider, 100, 100, 100, 100, 100, 100, 100);
        Button industrialPreset = createPresetButton(LocalizationCatalog.text("ui.economy.workbench.preset_industry"), eduSlider, lawSlider, healthSlider, welfareSlider, servicesSlider, infraSlider, militiaSlider, 75, 75, 75, 50, 75, 100, 75);
        Button securityPreset = createPresetButton(LocalizationCatalog.text("ui.economy.workbench.preset_security"), eduSlider, lawSlider, healthSlider, welfareSlider, servicesSlider, infraSlider, militiaSlider, 75, 100, 75, 75, 75, 75, 100);
        Button welfarePreset = createPresetButton(LocalizationCatalog.text("ui.economy.workbench.preset_welfare"), eduSlider, lawSlider, healthSlider, welfareSlider, servicesSlider, infraSlider, militiaSlider, 100, 75, 100, 100, 100, 75, 75);
        Button maxTaxPreset = new Button(LocalizationCatalog.text("ui.economy.workbench.preset_tax"));
        maxTaxPreset.setFont(Font.font("Verdana", 10));
        maxTaxPreset.setOnAction(e -> taxSlider.setValue(taxSlider.getMax()));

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
                parent.getLatestGameState(), report, budgetField, eduSlider, lawSlider, healthSlider, welfareSlider,
                servicesSlider, infraSlider, militiaSlider, taxSlider, middleTaxSlider, highTaxSlider,
                contributionSlider, transportShareSlider,
                biofuelShareSlider, eduValLbl, lawValLbl, healthValLbl, welfareValLbl, servicesValLbl, infraValLbl, militiaValLbl,
                taxValLbl, middleTaxValLbl, highTaxValLbl, contributionValLbl, sumLbl, balancePreviewLbl, taxPreviewLbl
        );

        eduSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        lawSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        healthSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        welfareSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        servicesSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        infraSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        militiaSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        taxSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        middleTaxSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        highTaxSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        contributionSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        transportShareSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        biofuelShareSlider.valueProperty().addListener((obs, oldV, newV) -> updateCalculations.run());
        updateCalculations.run();

        applyBtn.setOnAction(e -> {
            double eVal = eduSlider.getValue() / 100.0;
            double lVal = lawSlider.getValue() / 100.0;
            double hVal = healthSlider.getValue() / 100.0;
            double wVal = welfareSlider.getValue() / 100.0;
            double servicesVal = servicesSlider.getValue() / 100.0;
            double iVal = infraSlider.getValue() / 100.0;
            double mVal = militiaSlider.getValue() / 100.0;
            double tVal = taxSlider.getValue() / 100.0;
            double middleTaxVal = middleTaxSlider.getValue() / 100.0;
            double highTaxVal = highTaxSlider.getValue() / 100.0;
            double cVal = contributionSlider.getValue() / 100.0;

            SetSystemEconomyBudgetCommand cmd = new SetSystemEconomyBudgetCommand(
                    parent.getPlayerEmpireId(), report.systemId(), eVal, lVal, hVal, wVal, servicesVal, iVal,
                    mVal, tVal, cVal, middleTaxVal, highTaxVal
            );
            SetSystemServiceFundingPolicyCommand servicePolicy = new SetSystemServiceFundingPolicyCommand(
                    parent.getPlayerEmpireId(), report.systemId(), householdServiceSlider.getValue() / 100.0);
            SetSystemPublicTransportShareCommand transportPolicy = new SetSystemPublicTransportShareCommand(
                    parent.getPlayerEmpireId(), report.systemId(), transportShareSlider.getValue() / 100.0);
            SetSystemTransportBiofuelShareCommand biofuelPolicy = new SetSystemTransportBiofuelShareCommand(
                    parent.getPlayerEmpireId(), report.systemId(), biofuelShareSlider.getValue() / 100.0);

            HumanController controller = parent.getHumanController();
            if (controller != null) {
                controller.stageCommand(cmd);
                controller.stageCommand(servicePolicy);
                controller.stageCommand(transportPolicy);
                controller.stageCommand(biofuelPolicy);
                feedback.setText(LocalizationCatalog.text("ui.economy.workbench.queued"));
                feedback.setTextFill(Color.LIGHTGREEN);
            } else {
                feedback.setText(LocalizationCatalog.text("ui.economy.workbench.no_controller"));
            }
        });

        var snapshot = parent.getLatestGameState();
        var staffing = EducationStaffing.fromSnapshot(snapshot, economy);
        var educationFunding = snapshot == null ? null : WorkforceSkillPolicy.educationFunding(snapshot, economy);
        box.getChildren().addAll(title, desc, budgetRow, slidersGrid,
                bureaucratCapacitySummary(snapshot, report.systemId(), report.systemPopulation(), economy),
                serviceSectorSummary(snapshot, report.systemId()), educationStaffing(staffing, educationFunding),
                statusRow, presetsRow, actionRow);
        return box;
    }

    private static Label bureaucratCapacitySummary(GameState state, String systemId, long fallbackPopulation,
                                                    SystemEconomy economy) {
        long population = state == null ? fallbackPopulation
                : com.spaceconquest.engine.economy.SystemEconomyPopulation.count(state, systemId);
        long target = com.spaceconquest.engine.economy.PublicAdministrationCapacity.targetWorkers(population, economy);
        NumberFormat format = NumberFormat.getIntegerInstance(Locale.getDefault());
        String targetText = format.format(target);
        if (state == null) {
            return summaryLine(LocalizationCatalog.format(
                    "ui.economy.workbench.administration_staffing_unrecorded", targetText));
        }
        var accounts = state.householdAccounts().stream()
                .filter(account -> systemId.equals(account.systemId())).toList();
        if (accounts.isEmpty()) {
            return summaryLine(LocalizationCatalog.format(
                    "ui.economy.workbench.administration_staffing_unrecorded", targetText));
        }
        long paid = accounts.stream().filter(account -> "bureaucrat".equals(account.professionId()))
                .map(HouseholdAccount::employment).filter(java.util.Objects::nonNull)
                .mapToLong(HouseholdEmployment::publicWorkers).sum();
        double coverage = target <= 0 ? 100.0 : Math.min(100.0, 100.0 * paid / target);
        double capacity = com.spaceconquest.engine.economy.PublicAdministrationCapacity
                .efficiencyMultiplier(paid, target) * 100.0;
        return summaryLine(LocalizationCatalog.format("ui.economy.workbench.administration_staffing",
                targetText, format.format(paid), String.format(Locale.getDefault(), "%.0f", coverage),
                String.format(Locale.getDefault(), "%.0f", capacity)));
    }

    private static VBox serviceSectorSummary(GameState state, String systemId) {
        var section = new VBox(3);
        section.setId("system-service-sector-summary");
        section.setPadding(new Insets(8));
        section.setStyle("-fx-background-color: rgba(12, 25, 45, 0.75); -fx-background-radius: 5; " +
                "-fx-border-color: #497b9c; -fx-border-radius: 5;");
        var title = new Label(LocalizationCatalog.text("ui.economy.workbench.service_summary.title"));
        title.setTextFill(Color.LIGHTCYAN);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
        section.getChildren().add(title);
        if (state == null) {
            section.getChildren().add(summaryLine("ui.economy.workbench.service_summary.no_snapshot"));
            return section;
        }
        Set<String> bodies = systemBodyIds(state, systemId);
        Set<String> serviceBodies = new HashSet<>();
        state.householdAccounts().stream().filter(account -> bodies.contains(account.bodyId()))
                .map(com.spaceconquest.engine.economy.HouseholdAccount::bodyId).forEach(serviceBodies::add);
        state.industrialFacilities().stream().filter(facility -> bodies.contains(facility.planetId()))
                .map(com.spaceconquest.engine.industry.IndustrialFacility::planetId).forEach(serviceBodies::add);
        var accounts = state.businessLedger().serviceDeliveryByBody().values().stream()
                .filter(account -> bodies.contains(account.bodyId()) && account.lastSettledTurn() >= 0).toList();
        if (accounts.isEmpty()) {
            section.getChildren().add(summaryLine("ui.economy.workbench.service_summary.not_settled"));
            return section;
        }
        double required = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::requiredServiceUnits).sum();
        double baseline = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::baselineServiceUnits).sum();
        double delivered = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::deliveredServiceUnits).sum();
        double unmet = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::unmetServiceUnits).sum();
        double coverage = required <= 0 ? 1 : delivered / required;
        double baselineRatio = baseline <= 0 ? 1 : delivered / baseline;
        double efficiencyModifier = com.spaceconquest.engine.economy.ServiceSectorPolicy.load()
                .efficiencyModifier(baselineRatio);
        long settledTurn = accounts.stream().mapToLong(com.spaceconquest.engine.economy.ServiceDeliveryRecord::lastSettledTurn)
                .max().orElse(-1);
        long workers = accounts.stream().mapToLong(com.spaceconquest.engine.economy.ServiceDeliveryRecord::paidWorkers).sum();
        double household = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::householdReceiptsCredits).sum();
        double publicFunds = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::publicReceiptsCredits).sum();
        double factory = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::factoryReceiptsCredits).sum();
        double payroll = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::payrollCredits).sum();
        double inputs = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::consumerGoodsInputCredits).sum();
        double transportFuelInputs = accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::transportFuelInputCredits).sum();
        double publicTransportReceipts = accounts.stream().mapToDouble(
                com.spaceconquest.engine.economy.ServiceDeliveryRecord::publicTransportReceiptsCredits).sum();
        double privateTransportReceipts = accounts.stream().mapToDouble(
                com.spaceconquest.engine.economy.ServiceDeliveryRecord::privateTransportReceiptsCredits).sum();
        var planetarySurfaceBodies = com.spaceconquest.engine.economy.PlanetaryTransportPolicy
                .planetarySurfaceBodyIds(state.solarSystems());
        double transportPopulation = accounts.stream().filter(account ->
                planetarySurfaceBodies.contains(account.bodyId())).mapToDouble(account ->
                com.spaceconquest.engine.economy.PlanetaryTransportPolicy.bodyPopulation(state,
                        account.bodyId())).sum();
        double effectivePublicTransportShare = transportPopulation <= 0
                ? com.spaceconquest.engine.economy.PlanetaryTransportPolicy.publicTransportShare()
                : accounts.stream().filter(account -> planetarySurfaceBodies.contains(account.bodyId()))
                .mapToDouble(account ->
                com.spaceconquest.engine.economy.PlanetaryTransportPolicy.effectivePublicTransportShare(state,
                        account.bodyId())
                        * com.spaceconquest.engine.economy.PlanetaryTransportPolicy.bodyPopulation(state,
                        account.bodyId())).sum() / transportPopulation;
        double biofuelTargetShare = transportPopulation <= 0
                ? com.spaceconquest.engine.economy.PlanetaryTransportPolicy.referenceBiofuelShare()
                : accounts.stream().filter(account -> planetarySurfaceBodies.contains(account.bodyId()))
                .mapToDouble(account ->
                com.spaceconquest.engine.economy.PlanetaryTransportPolicy.biofuelShare(state, account.bodyId())
                        * com.spaceconquest.engine.economy.PlanetaryTransportPolicy.bodyPopulation(state,
                        account.bodyId())).sum() / transportPopulation;
        Map<String, Double> deliveredFuelKg = new HashMap<>();
        Map<String, Double> requestedFuelKg = new HashMap<>();
        accounts.forEach(account -> account.transportFuelPurchasedKg().forEach((resourceId, kilograms) ->
                deliveredFuelKg.merge(resourceId, kilograms, Double::sum)));
        accounts.forEach(account -> account.transportFuelDemandKg().forEach((resourceId, kilograms) ->
                requestedFuelKg.merge(resourceId, kilograms, Double::sum)));
        double deliveredBiofuelKg = deliveredFuelKg.getOrDefault(
                com.spaceconquest.engine.economy.PlanetaryTransportPolicy.resourceId("biofuel"), 0.0);
        double deliveredFossilKg = deliveredFuelKg.getOrDefault(
                com.spaceconquest.engine.economy.PlanetaryTransportPolicy.resourceId("fossilFuel"), 0.0);
        double deliveredFuelTotalKg = deliveredBiofuelKg + deliveredFossilKg;
        double deliveredBiofuelShare = deliveredFuelTotalKg <= 0 ? 0 : deliveredBiofuelKg / deliveredFuelTotalKg;
        double transportFuelCoverage = transportPopulation <= 0
                ? accounts.stream().mapToDouble(com.spaceconquest.engine.economy.ServiceDeliveryRecord::transportFuelCoverage)
                .average().orElse(0)
                : accounts.stream().mapToDouble(account -> account.transportFuelCoverage()
                * com.spaceconquest.engine.economy.PlanetaryTransportPolicy.bodyPopulation(state,
                        account.bodyId())).sum() / transportPopulation;
        double transportElectricityRequestedKwh = accounts.stream().mapToDouble(
                com.spaceconquest.engine.economy.ServiceDeliveryRecord::transportElectricityRequestedKwh).sum();
        double transportElectricityDeliveredKwh = accounts.stream().mapToDouble(
                com.spaceconquest.engine.economy.ServiceDeliveryRecord::transportElectricityDeliveredKwh).sum();
        String transportElectricityCoverage = fuelCoveragePercent(transportElectricityRequestedKwh,
                transportElectricityDeliveredKwh);
        section.getChildren().add(summaryLine(LocalizationCatalog.format(
                "ui.economy.workbench.service_summary.output", formatServiceUnits(delivered),
                formatServiceUnits(required), String.format(Locale.getDefault(), "%.1f", coverage * 100), workers,
                formatServiceUnits(unmet), settledTurn, String.format(Locale.getDefault(), "%.2f", baselineRatio),
                String.format(Locale.getDefault(), "%+.0f", efficiencyModifier * 100))));
        var categoryCoverage = ServiceCategoryCoverageSummary.from(accounts);
        if (categoryCoverage.available()) {
            section.getChildren().add(summaryLine(LocalizationCatalog.format(
                    "ui.economy.workbench.service_summary.category_coverage",
                    formatServiceUnits(categoryCoverage.basic().deliveredUnits()),
                    formatServiceUnits(categoryCoverage.basic().requiredUnits()),
                    categoryCoverageLabel(categoryCoverage.basic()),
                    formatServiceUnits(categoryCoverage.skilled().deliveredUnits()),
                    formatServiceUnits(categoryCoverage.skilled().requiredUnits()),
                    categoryCoverageLabel(categoryCoverage.skilled()),
                    formatServiceUnits(categoryCoverage.professional().deliveredUnits()),
                    formatServiceUnits(categoryCoverage.professional().requiredUnits()),
                    categoryCoverageLabel(categoryCoverage.professional()))));
        } else {
            section.getChildren().add(summaryLine(
                    "ui.economy.workbench.service_summary.category_coverage_unavailable"));
        }
        var settlementCoverage = ServiceSettlementCoverage.from(serviceBodies,
                state.businessLedger().serviceDeliveryByBody().values());
        if (!settlementCoverage.complete()) {
            section.getChildren().add(summaryLine(LocalizationCatalog.format(
                    "ui.economy.workbench.service_summary.partial_settlement",
                    settlementCoverage.settledBodies(), settlementCoverage.activeBodies())));
        }
        section.getChildren().add(summaryLine(LocalizationCatalog.format(
                "ui.economy.workbench.service_summary.receipts", formatCredits(household),
                formatCredits(publicFunds), formatCredits(factory), formatCredits(payroll), formatCredits(inputs),
                formatCredits(transportFuelInputs))));
        section.getChildren().add(summaryLine(LocalizationCatalog.format(
                "ui.economy.workbench.service_summary.transport_fuel",
                String.format(Locale.getDefault(), "%.1f", effectivePublicTransportShare * 100),
                String.format(Locale.getDefault(), "%.1f", (1 - biofuelTargetShare) * 100),
                String.format(Locale.getDefault(), "%.1f", biofuelTargetShare * 100),
                String.format(Locale.getDefault(), "%.1f", (1 - deliveredBiofuelShare) * 100),
                String.format(Locale.getDefault(), "%.1f", deliveredBiofuelShare * 100),
                formatFuelMass(deliveredFossilKg), formatFuelMass(deliveredBiofuelKg),
                formatCredits(publicTransportReceipts), formatCredits(privateTransportReceipts),
                formatCredits(transportFuelInputs),
                String.format(Locale.getDefault(), "%.1f", transportFuelCoverage * 100))));
        String fossilFuelId = com.spaceconquest.engine.economy.PlanetaryTransportPolicy.resourceId("fossilFuel");
        String biofuelId = com.spaceconquest.engine.economy.PlanetaryTransportPolicy.resourceId("biofuel");
        double requestedFossilKg = requestedFuelKg.getOrDefault(fossilFuelId, 0.0);
        double requestedBiofuelKg = requestedFuelKg.getOrDefault(biofuelId, 0.0);
        section.getChildren().add(summaryLine(LocalizationCatalog.format(
                "ui.economy.workbench.service_summary.transport_fuel_carriers",
                formatFuelMass(requestedFossilKg), formatFuelMass(deliveredFossilKg),
                fuelCoveragePercent(requestedFossilKg, deliveredFossilKg),
                formatFuelMass(requestedBiofuelKg), formatFuelMass(deliveredBiofuelKg),
                fuelCoveragePercent(requestedBiofuelKg, deliveredBiofuelKg))));
        section.getChildren().add(summaryLine(LocalizationCatalog.format(
                "ui.economy.workbench.service_summary.transport_electricity",
                formatFuelMass(transportElectricityRequestedKwh),
                formatFuelMass(transportElectricityDeliveredKwh), transportElectricityCoverage)));
        var categoryReceipts = ServiceReceiptCategorySummary.from(accounts);
        if (categoryReceipts.available()) {
            var basic = categoryReceipts.basic();
            var skilled = categoryReceipts.skilled();
            var professional = categoryReceipts.professional();
            section.getChildren().add(summaryLine(LocalizationCatalog.format(
                    "ui.economy.workbench.service_summary.receipts_by_category",
                    formatCredits(basic.householdCredits()), formatCredits(basic.publicCredits()),
                    formatCredits(basic.factoryCredits()), formatCredits(skilled.householdCredits()),
                    formatCredits(skilled.publicCredits()), formatCredits(skilled.factoryCredits()),
                    formatCredits(professional.householdCredits()),
                    formatCredits(professional.publicCredits()), formatCredits(professional.factoryCredits()))));
        } else {
            section.getChildren().add(summaryLine(
                    "ui.economy.workbench.service_summary.receipts_by_category_unavailable"));
        }
        double publicSupport = publicServiceSupportUnits(state, bodies, null);
        double defenceSupport = publicServiceSupportUnits(state, bodies, "militia");
        var categoryPolicy = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
        var demandPolicy = com.spaceconquest.engine.economy.HouseholdDemandPolicy.load();
        double residentDemand = state.householdAccounts().stream()
                .filter(account -> bodies.contains(account.bodyId()))
                .mapToDouble(account -> categoryPolicy.totalResidentUnits(account.headcount(),
                        demandPolicy.stratum(account.professionId())))
                .sum();
        double factoryDemand = Math.max(0.0, required - residentDemand - publicSupport);
        section.getChildren().add(summaryLine(LocalizationCatalog.format(
                "ui.economy.workbench.service_summary.demand_sources", formatServiceUnits(residentDemand),
                formatServiceUnits(factoryDemand), formatServiceUnits(publicSupport), formatServiceUnits(defenceSupport))));
        var employment = serviceEmploymentSummary(workers);
        section.getChildren().add(summaryLine(LocalizationCatalog.format(
                "ui.economy.workbench.service_summary.employment",
                String.format(Locale.getDefault(), "%.1f", employment.globalReferencePercent()),
                employment.paidServiceWorkers())));
        AccessibleUi.apply(section);
        return section;
    }

    private record ServiceEmploymentSummary(double globalReferencePercent, long paidServiceWorkers) {}

    private static ServiceEmploymentSummary serviceEmploymentSummary(long paidServiceWorkers) {
        var policy = com.spaceconquest.engine.economy.ServiceSectorPolicy.load();
        return new ServiceEmploymentSummary(policy.globalServiceEmploymentReferenceFraction() * 100,
                paidServiceWorkers);
    }

    private static double publicServiceSupportUnits(GameState state, Set<String> bodies, String selectedSector) {
        var policy = com.spaceconquest.engine.economy.PublicSectorServicePolicy.load();
        return state.householdAccounts().stream().filter(account -> bodies.contains(account.bodyId()))
                .mapToDouble(account -> {
                    String sector = policy.sectorForProfession(account.professionId());
                    if (sector == null || selectedSector != null && !selectedSector.equals(sector)) return 0.0;
                    return policy.dailyUnits(sector, account.employment().publicWorkers());
                }).sum();
    }

    private static Set<String> systemBodyIds(GameState state, String systemId) {
        Set<String> bodies = new HashSet<>();
        state.solarSystems().stream().filter(system -> systemId.equals(system.id())).forEach(system -> {
            system.planets().forEach(planet -> {
                bodies.add(planet.id());
                planet.moons().forEach(moon -> bodies.add(moon.id()));
            });
            system.asteroidBelts().forEach(belt -> bodies.add(belt.id()));
        });
        state.orbitalStations().stream().filter(station -> systemId.equals(station.systemId()))
                .forEach(station -> bodies.add(station.id()));
        return bodies;
    }

    private static Label summaryLine(String text) {
        var label = new Label(text);
        label.setWrapText(true);
        label.setTextFill(Color.WHITE);
        label.setFont(Font.font("Verdana", 10));
        label.setMinWidth(0);
        return label;
    }

    private static Label createServiceSplitLabel(double householdPercent) {
        Label label = new Label(serviceSplitText(householdPercent));
        label.setTextFill(Color.LIGHTCYAN);
        label.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
        label.setWrapText(true);
        label.setMinWidth(0);
        return label;
    }

    private static String serviceSplitText(double householdPercent) {
        return LocalizationCatalog.format("ui.economy.workbench.service_split_readout",
                String.format(Locale.getDefault(), "%.0f", householdPercent),
                String.format(Locale.getDefault(), "%.0f", 100.0 - householdPercent));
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
            GameState state,
            SystemEconomyReport report,
            TextField budgetField,
            Slider eduSlider, Slider lawSlider, Slider healthSlider, Slider welfareSlider, Slider servicesSlider,
            Slider infraSlider, Slider militiaSlider,
            Slider taxSlider, Slider middleTaxSlider, Slider highTaxSlider, Slider contributionSlider,
            Slider transportShareSlider, Slider biofuelShareSlider,
            Label eduValLbl, Label lawValLbl, Label healthValLbl, Label welfareValLbl, Label servicesValLbl,
            Label infraValLbl, Label militiaValLbl,
            Label taxValLbl, Label middleTaxValLbl, Label highTaxValLbl, Label contributionValLbl,
            Label sumLbl, Label balancePreviewLbl, Label taxPreviewLbl
    ) {
        var need = state == null ? PublicSectorBudgetRequirements.forPopulation(report.systemPopulation(),
                report.economy().householdServiceRequirementShare(), transportShareSlider.getValue() / 100.0,
                biofuelShareSlider.getValue() / 100.0)
                : PublicSectorBudgetRequirements.forSystem(state, report.systemId(), report.economy().empireId(),
                com.spaceconquest.engine.economy.SystemEconomyPopulation.count(state, report.systemId()),
                report.economy().householdServiceRequirementShare(), transportShareSlider.getValue() / 100.0,
                biofuelShareSlider.getValue() / 100.0);
        double edu = need.education() * eduSlider.getValue() / 100.0;
        double law = need.lawAndOrder() * lawSlider.getValue() / 100.0;
        double health = need.healthServices() * healthSlider.getValue() / 100.0;
        double welfare = need.welfare() * welfareSlider.getValue() / 100.0;
        double services = need.publicServices() * servicesSlider.getValue() / 100.0;
        double infra = need.infrastructure() * infraSlider.getValue() / 100.0;
        double militia = need.planetaryMilitias() * militiaSlider.getValue() / 100.0;
        double budget = edu + law + health + welfare + services + infra + militia;
        budgetField.setText(formatCredits(budget));
        sumLbl.setText(LocalizationCatalog.format("ui.economy.workbench.calculated_budget", formatCredits(budget)));
        sumLbl.setTextFill(Color.LIGHTGREEN);

        setAllocationReadout(eduValLbl, eduSlider.getValue(), edu, need.education());
        setAllocationReadout(lawValLbl, lawSlider.getValue(), law, need.lawAndOrder());
        setAllocationReadout(healthValLbl, healthSlider.getValue(), health, need.healthServices());
        setAllocationReadout(welfareValLbl, welfareSlider.getValue(), welfare, need.welfare());
        setAllocationReadout(servicesValLbl, servicesSlider.getValue(), services, need.publicServices());
        setAllocationReadout(infraValLbl, infraSlider.getValue(), infra, need.infrastructure());
        setAllocationReadout(militiaValLbl, militiaSlider.getValue(), militia, need.planetaryMilitias());
        contributionValLbl.setText(LocalizationCatalog.format("ui.economy.workbench.contribution_readout",
                String.format(Locale.getDefault(), "%+.1f", contributionSlider.getValue()),
                signed(budget * contributionSlider.getValue() / 100.0)));

        taxValLbl.setText(LocalizationCatalog.format("ui.economy.workbench.proposed_tax",
                String.format(Locale.getDefault(), "%.1f", taxSlider.getValue())));
        middleTaxValLbl.setText(LocalizationCatalog.format("ui.economy.workbench.proposed_tax",
                String.format(Locale.getDefault(), "%.1f", middleTaxSlider.getValue())));
        highTaxValLbl.setText(LocalizationCatalog.format("ui.economy.workbench.proposed_tax",
                String.format(Locale.getDefault(), "%.1f", highTaxSlider.getValue())));
        balancePreviewLbl.setText(report.fromBalanceSheets()
                ? LocalizationCatalog.format("ui.economy.workbench.last_balance", signed(report.netSystemBalance()))
                : LocalizationCatalog.text("ui.economy.workbench.no_balance"));
        updateTaxPreview(state, report, taxSlider, middleTaxSlider, highTaxSlider, taxPreviewLbl);
    }

    private static void updateTaxPreview(GameState state, SystemEconomyReport report,
                                         Slider basicRate, Slider middleRate, Slider highRate, Label label) {
        if (state == null) {
            label.setText(LocalizationCatalog.text("ui.economy.workbench.tax_preview_unavailable"));
            return;
        }
        double estimate = 0;
        double observedHouseholdTax = 0;
        boolean foundHouseholds = false;
        for (var account : state.householdAccounts()) {
            if (!report.systemId().equals(account.systemId()) || !report.empireId().equals(account.empireId())
                    || account.headcount() <= 0) continue;
            double monthlyPerResident = account.incomeStatus()
                    .recentDailyTaxableArtisanIncomePerResidentCredits().isEmpty()
                    ? 30.0 * (account.wageIncomeCredits() + account.selfEmploymentIncomeCredits()) / account.headcount()
                    : 30.0 * account.wageIncomeCredits() / account.headcount()
                            + 30.0 * account.incomeStatus().estimatedDailyTaxableArtisanIncomePerResidentCredits();
            estimate += PersonalIncomeTax.dailyTax(monthlyPerResident, account.headcount(),
                    basicRate.getValue() / 100.0, middleRate.getValue() / 100.0, highRate.getValue() / 100.0);
            observedHouseholdTax += account.incomeTaxPaidCredits();
            foundHouseholds = true;
        }
        boolean hasSettledLedger = report.fromBalanceSheets();
        double observed = hasSettledLedger ? report.colonialTaxes() : observedHouseholdTax;
        label.setText(foundHouseholds || hasSettledLedger
                ? LocalizationCatalog.format("ui.economy.workbench.tax_receipt_preview",
                        String.format(Locale.getDefault(), "%,.0f", estimate),
                        String.format(Locale.getDefault(), "%,.0f", observed))
                : LocalizationCatalog.text("ui.economy.workbench.tax_preview_unavailable"));
    }

    private static void setAllocationReadout(Label label, double percentage, double funded, double requirement) {
        label.setText(LocalizationCatalog.format("ui.economy.workbench.sector_funding_readout",
                String.format(Locale.getDefault(), "%.0f", percentage), formatCredits(funded), formatCredits(requirement)));
    }

    private static void addSectorHelp(Slider slider, Label amount, String localizationKey,
                                      double serviceSupportCredits) {
        String description = LocalizationCatalog.text(localizationKey);
        if (serviceSupportCredits > 0) description += "\n" + LocalizationCatalog.format(
                "ui.economy.workbench.help.support_cost", formatCredits(serviceSupportCredits));
        Tooltip.install(slider, sectorTooltip(description));
        Tooltip.install(amount, sectorTooltip(description));
    }

    private static Tooltip sectorTooltip(String description) {
        Tooltip tooltip = new Tooltip(description);
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(360);
        return tooltip;
    }

    private static void addTaxBandHelp(Slider slider, String description) {
        Tooltip.install(slider, sectorTooltip(description));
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
        String pattern = magnitude < 1000.0 ? "%.2f" : "%,.0f";
        return String.format(Locale.getDefault(), pattern, value);
    }

    static String formatServiceUnits(double value) {
        double magnitude = Math.abs(value);
        String pattern = magnitude < 1000.0 ? "%.2f" : "%,.0f";
        return String.format(Locale.getDefault(), pattern, value);
    }

    private static String formatFuelMass(double kilograms) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.getDefault());
        format.setMaximumFractionDigits(0);
        return format.format(Math.max(0, kilograms));
    }

    private static String fuelCoveragePercent(double requestedKg, double deliveredKg) {
        if (requestedKg <= 0) return "—";
        return String.format(Locale.getDefault(), "%.1f", Math.clamp(deliveredKg / requestedKg, 0, 1) * 100);
    }

    static String categoryCoverageLabel(
            com.spaceconquest.engine.economy.ServiceCategoryResult result) {
        if (result.requiredUnits() <= 0) return LocalizationCatalog.text(
                "ui.economy.workbench.service_summary.no_category_requirement");
        return String.format(Locale.getDefault(), "%.1f%%", result.deliveryRatio() * 100);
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

    public static Button createPresetButton(String title, Slider s1, Slider s2, Slider s3, Slider s4,
            Slider s5, Slider s6, double v1, double v2, double v3, double v4, double v5, double v6) {
        Button btn = createPresetButton(title, s1, s2, s3, s5, s6, v1, v2, v3, v5, v6);
        btn.setOnAction(e -> {
            s1.setValue(v1);
            s2.setValue(v2);
            s3.setValue(v3);
            s4.setValue(v4);
            s5.setValue(v5);
            s6.setValue(v6);
        });
        return btn;
    }

    public static Button createPresetButton(String title, Slider s1, Slider s2, Slider s3, Slider s4,
            Slider s5, Slider s6, Slider s7, double v1, double v2, double v3, double v4,
            double v5, double v6, double v7) {
        Button btn = createPresetButton(title, s1, s2, s3, s4, s6, s7, v1, v2, v3, v4, v6, v7);
        btn.setOnAction(e -> {
            s1.setValue(v1); s2.setValue(v2); s3.setValue(v3); s4.setValue(v4);
            s5.setValue(v5); s6.setValue(v6); s7.setValue(v7);
        });
        return btn;
    }
}
